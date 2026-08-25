package com.dg.precaldnp.vision

import android.graphics.PointF
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Proyección geométrica FIL físico 2D -> superficie curva 3D -> foto.
 *
 * CONTRATO:
 *
 * - authority=false
 * - NO modifica FIL exportado.
 * - NO modifica HBOX/VBOX/FED/CIRC oficiales.
 * - BASE define exclusivamente la familia física de curvatura Z.
 * - Los puntos FIL llegan en milímetros.
 * - La cámara se describe con intrínsecos REALES.
 * - La pose aro -> cámara se recibe explícitamente.
 * - La salida proyectada queda expresada en píxeles del sistema
 *   correspondiente a los intrínsecos suministrados.
 *
 * IMPORTANTE:
 *
 * Android Camera2:
 *
 * LENS_INTRINSIC_CALIBRATION:
 * [fx, fy, cx, cy, skew]
 *
 * LENS_DISTORTION:
 * [k1, k2, k3, p1, p2]
 *
 * Esta clase conserva ese convenio explícitamente.
 *
 * Todavía NO resuelve:
 * - crop del sensor -> bitmap final;
 * - rotación EXIF / display;
 * - CameraX ViewPort;
 * - pose mediante solvePnP;
 *
 * Esos datos deberán llegar ya correctamente transformados desde captura.
 */
object FilPhotoGeometry3250 {

    // ============================================================
    // Cámara
    // ============================================================

    data class CameraModel3250(

        /** Focal horizontal en píxeles. */
        val fxPx3250: Double,

        /** Focal vertical en píxeles. */
        val fyPx3250: Double,

        /** Punto principal X en píxeles. */
        val cxPx3250: Double,

        /** Punto principal Y en píxeles. */
        val cyPx3250: Double,

        /** Skew del sensor. Normalmente 0 o muy pequeño. */
        val skewPx3250: Double = 0.0,

        /**
         * Brown-Conrady en orden Android Camera2:
         *
         * k1, k2, k3, p1, p2
         *
         * Puede venir vacío si el dispositivo no expone LENS_DISTORTION.
         */

        val distortionAndroid3250: DoubleArray = doubleArrayOf(),

        /**
         * Dimensiones del sistema de píxeles al cual pertenecen
         * fx/fy/cx/cy.
         *
         * No son obligatorias para proyectar matemáticamente,
         * pero sirven para auditar coherencia.
         */
        val imageWidthPx3250: Int = 0,
        val imageHeightPx3250: Int = 0
    )

    // ============================================================
    // Pose
    // ============================================================

    /**
     * Transformación rígida:
     *
     * P_camera = R * P_fil + t
     *
     * R es una matriz 3x3 row-major.
     * t está en milímetros.
     *
     * El origen FIL lo define esta clase en el centro geométrico
     * del bounding box 2D del contorno.
     */
    data class Pose3250(
        val rotationMatrixRowMajor3250: DoubleArray,
        val txMm3250: Double,
        val tyMm3250: Double,
        val tzMm3250: Double
    ) {
        init {
            require(rotationMatrixRowMajor3250.size == 9) {
                "rotationMatrixRowMajor3250 must contain 9 values"
            }
        }

        companion object {

            /**
             * Sólo para inicialización explícita.
             *
             * NO significa pose conocida.
             *
             * tz debe ser real y provenir de pose/captura.
             */
            fun identity3250(
                tzMm3250: Double
            ): Pose3250 =
                Pose3250(
                    rotationMatrixRowMajor3250 = doubleArrayOf(
                        1.0, 0.0, 0.0,
                        0.0, 1.0, 0.0,
                        0.0, 0.0, 1.0
                    ),
                    txMm3250 = 0.0,
                    tyMm3250 = 0.0,
                    tzMm3250 = tzMm3250
                )
        }
    }

    // ============================================================
    // Geometría
    // ============================================================

    data class Point3D3250(
        val xMm3250: Double,
        val yMm3250: Double,
        val zMm3250: Double
    )

    data class CameraPoint3250(
        val xMm3250: Double,
        val yMm3250: Double,
        val zMm3250: Double
    )

    // ============================================================
    // Auditoría
    // ============================================================

    data class Audit3250(
        val authority3250: Boolean = false,

        val curveBase3250: Double,

        val radiusCurveMm3250: Double,

        val supportHalfWidthMm3250: Double,

        val zMaxMm3250: Double,

        val minCameraDepthMm3250: Double,

        val maxCameraDepthMm3250: Double,

        val projectedInsideImageCount3250: Int,

        val projectedOutsideImageCount3250: Int,

        val totalProjectedCount3250: Int,

        val cameraModelValid3250: Boolean,

        val poseValid3250: Boolean,

        val valid3250: Boolean,

        val reason3250: String
    )

    data class Result3250(
        val sourcePtsMm3250: List<PointF>,

        /** FIL físico después de aplicar curvatura Z. */
        val points3D3250: List<Point3D3250>,

        /** Mismos puntos ya transformados al sistema cámara. */
        val cameraPoints3250: List<CameraPoint3250>,

        /** Resultado final de proyección en píxeles. */
        val projectedPtsPx3250: List<PointF>,

        val audit3250: Audit3250
    )

    // ============================================================
    // API principal
    // ============================================================

    fun projectToPhoto3250(
        ptsMm3250: List<PointF>,
        curveBase3250: Double,
        camera3250: CameraModel3250,
        pose3250: Pose3250
    ): Result3250 {

        // --------------------------------------------------------
        // 1. Validación de entrada
        // --------------------------------------------------------

        val clean3250 =
            ptsMm3250.filter {
                it.x.isFinite() &&
                        it.y.isFinite()
            }

        val cameraValid3250 =
            isCameraModelValid3250(camera3250)

        val poseValid3250 =
            isPoseValid3250(pose3250)

        if (
            clean3250.size < 16 ||
            !curveBase3250.isFinite() ||
            curveBase3250 <= 0.0 ||
            !cameraValid3250 ||
            !poseValid3250
        ) {
            return invalidResult3250(
                sourcePtsMm3250 = ptsMm3250,
                curveBase3250 = curveBase3250,
                cameraValid3250 = cameraValid3250,
                poseValid3250 = poseValid3250,
                reason3250 = "bad_input"
            )
        }

        // --------------------------------------------------------
        // 2. Centro y soporte físico del FIL
        // --------------------------------------------------------

        val minX3250 =
            clean3250.minOf { it.x.toDouble() }

        val maxX3250 =
            clean3250.maxOf { it.x.toDouble() }

        val minY3250 =
            clean3250.minOf { it.y.toDouble() }

        val maxY3250 =
            clean3250.maxOf { it.y.toDouble() }

        val centerX3250 =
            (minX3250 + maxX3250) * 0.5

        val centerY3250 =
            (minY3250 + maxY3250) * 0.5

        val supportHalfWidthMm3250 =
            (maxX3250 - minX3250) * 0.5

        // --------------------------------------------------------
        // 3. BASE -> radio físico
        //
        // Fórmula conservada del modelo actual:
        //
        // R = 530 / BASE
        //
        // BASE 4 -> 132.5 mm
        // BASE 8 -> 66.25 mm
        // --------------------------------------------------------

        val radiusCurveMm3250 =
            530.0 / curveBase3250

        if (
            supportHalfWidthMm3250 <= 0.0 ||
            supportHalfWidthMm3250 >= radiusCurveMm3250
        ) {
            return invalidResult3250(
                sourcePtsMm3250 = ptsMm3250,
                curveBase3250 = curveBase3250,
                radiusCurveMm3250 = radiusCurveMm3250,
                supportHalfWidthMm3250 =
                    supportHalfWidthMm3250,
                cameraValid3250 = cameraValid3250,
                poseValid3250 = poseValid3250,
                reason3250 =
                    "support_width_outside_curve_radius"
            )
        }

        val supportRoot3250 =
            sqrt(
                max(
                    0.0,
                    radiusCurveMm3250 *
                            radiusCurveMm3250 -
                            supportHalfWidthMm3250 *
                            supportHalfWidthMm3250
                )
            )

        // --------------------------------------------------------
        // 4. FIL 2D -> superficie 3D física
        //
        // Z=0 exactamente en x = +/- supportHalfWidth.
        //
        // El centro del aro queda adelantado respecto del plano
        // de apoyo según la BASE.
        // --------------------------------------------------------

        val points3D3250 =
            ArrayList<Point3D3250>(clean3250.size)

        var zMax3250 = 0.0

        clean3250.forEach { p3250 ->

            val xMm3250 =
                p3250.x.toDouble() - centerX3250

            val yMm3250 =
                p3250.y.toDouble() - centerY3250

            val inside3250 =
                (
                        radiusCurveMm3250 *
                                radiusCurveMm3250 -
                                xMm3250 *
                                xMm3250
                        ).coerceAtLeast(0.0)

            val zMm3250 =
                supportRoot3250 - sqrt(inside3250)

            zMax3250 =
                max(
                    zMax3250,
                    abs(zMm3250)
                )

            points3D3250 +=
                Point3D3250(
                    xMm3250 = xMm3250,
                    yMm3250 = yMm3250,
                    zMm3250 = zMm3250
                )
        }

        // --------------------------------------------------------
        // 5. Mundo FIL -> cámara
        // --------------------------------------------------------

        val cameraPoints3250 =
            ArrayList<CameraPoint3250>(
                points3D3250.size
            )

        val projected3250 =
            ArrayList<PointF>(
                points3D3250.size
            )

        var minDepth3250 =
            Double.POSITIVE_INFINITY

        var maxDepth3250 =
            Double.NEGATIVE_INFINITY

        var insideImage3250 = 0
        var outsideImage3250 = 0

        for (p3250 in points3D3250) {

            val pc3250 =
                transformToCamera3250(
                    p3250 = p3250,
                    pose3250 = pose3250
                )

            cameraPoints3250 += pc3250

            minDepth3250 =
                kotlin.math.min(
                    minDepth3250,
                    pc3250.zMm3250
                )

            maxDepth3250 =
                kotlin.math.max(
                    maxDepth3250,
                    pc3250.zMm3250
                )

            // Detrás de cámara o exactamente sobre plano focal.
            if (
                !pc3250.zMm3250.isFinite() ||
                pc3250.zMm3250 <= 0.0
            ) {
                return Result3250(
                    sourcePtsMm3250 = clean3250,
                    points3D3250 = points3D3250,
                    cameraPoints3250 = cameraPoints3250,
                    projectedPtsPx3250 = projected3250,
                    audit3250 =
                        Audit3250(
                            authority3250 = false,
                            curveBase3250 = curveBase3250,
                            radiusCurveMm3250 =
                                radiusCurveMm3250,
                            supportHalfWidthMm3250 =
                                supportHalfWidthMm3250,
                            zMaxMm3250 =
                                zMax3250,
                            minCameraDepthMm3250 =
                                minDepth3250,
                            maxCameraDepthMm3250 =
                                maxDepth3250,
                            projectedInsideImageCount3250 =
                                insideImage3250,
                            projectedOutsideImageCount3250 =
                                outsideImage3250,
                            totalProjectedCount3250 =
                                projected3250.size,
                            cameraModelValid3250 =
                                cameraValid3250,
                            poseValid3250 =
                                poseValid3250,
                            valid3250 = false,
                            reason3250 =
                                "point_behind_camera"
                        )
                )
            }

            // ----------------------------------------------------
            // 6. Normalización perspectiva
            // ----------------------------------------------------

            val xn3250 =
                pc3250.xMm3250 /
                        pc3250.zMm3250

            val yn3250 =
                pc3250.yMm3250 /
                        pc3250.zMm3250

            // ----------------------------------------------------
            // 7. Distorsión Brown-Conrady
            //
            // Android:
            //
            // [k1, k2, k3, p1, p2]
            // ----------------------------------------------------

            val distorted3250 =
                distortNormalizedAndroid3250(
                    x3250 = xn3250,
                    y3250 = yn3250,
                    distortionAndroid3250 =
                        camera3250.distortionAndroid3250
                )

            // ----------------------------------------------------
            // 8. Intrínsecos reales
            //
            // K =
            //
            // [ fx  s  cx ]
            // [  0 fy  cy ]
            // [  0  0   1 ]
            //
            // ----------------------------------------------------

            val px3250 =
                camera3250.fxPx3250 *
                        distorted3250.first +
                        camera3250.skewPx3250 *
                        distorted3250.second +
                        camera3250.cxPx3250

            val py3250 =
                camera3250.fyPx3250 *
                        distorted3250.second +
                        camera3250.cyPx3250

            if (
                !px3250.isFinite() ||
                !py3250.isFinite()
            ) {
                return Result3250(
                    sourcePtsMm3250 = clean3250,
                    points3D3250 = points3D3250,
                    cameraPoints3250 = cameraPoints3250,
                    projectedPtsPx3250 = projected3250,
                    audit3250 =
                        Audit3250(
                            authority3250 = false,
                            curveBase3250 =
                                curveBase3250,
                            radiusCurveMm3250 =
                                radiusCurveMm3250,
                            supportHalfWidthMm3250 =
                                supportHalfWidthMm3250,
                            zMaxMm3250 =
                                zMax3250,
                            minCameraDepthMm3250 =
                                minDepth3250,
                            maxCameraDepthMm3250 =
                                maxDepth3250,
                            projectedInsideImageCount3250 =
                                insideImage3250,
                            projectedOutsideImageCount3250 =
                                outsideImage3250,
                            totalProjectedCount3250 =
                                projected3250.size,
                            cameraModelValid3250 =
                                cameraValid3250,
                            poseValid3250 =
                                poseValid3250,
                            valid3250 = false,
                            reason3250 =
                                "non_finite_projection"
                        )
                )
            }

            projected3250 +=
                PointF(
                    px3250.toFloat(),
                    py3250.toFloat()
                )

            if (
                camera3250.imageWidthPx3250 > 0 &&
                camera3250.imageHeightPx3250 > 0
            ) {
                val inside3250 =
                    px3250 >= 0.0 &&
                            px3250 <
                            camera3250.imageWidthPx3250 &&
                            py3250 >= 0.0 &&
                            py3250 <
                            camera3250.imageHeightPx3250

                if (inside3250) {
                    insideImage3250++
                } else {
                    outsideImage3250++
                }
            }
        }

        // --------------------------------------------------------
        // 9. Resultado
        // --------------------------------------------------------

        return Result3250(
            sourcePtsMm3250 = clean3250,
            points3D3250 = points3D3250,
            cameraPoints3250 = cameraPoints3250,
            projectedPtsPx3250 = projected3250,
            audit3250 =
                Audit3250(
                    authority3250 = false,
                    curveBase3250 =
                        curveBase3250,
                    radiusCurveMm3250 =
                        radiusCurveMm3250,
                    supportHalfWidthMm3250 =
                        supportHalfWidthMm3250,
                    zMaxMm3250 =
                        zMax3250,
                    minCameraDepthMm3250 =
                        minDepth3250,
                    maxCameraDepthMm3250 =
                        maxDepth3250,
                    projectedInsideImageCount3250 =
                        insideImage3250,
                    projectedOutsideImageCount3250 =
                        outsideImage3250,
                    totalProjectedCount3250 =
                        projected3250.size,
                    cameraModelValid3250 =
                        cameraValid3250,
                    poseValid3250 =
                        poseValid3250,
                    valid3250 = true,
                    reason3250 =
                        "ok_real_camera_projection_audit_only"
                )
        )
    }

    // ============================================================
    // Pose
    // ============================================================

    private fun transformToCamera3250(
        p3250: Point3D3250,
        pose3250: Pose3250
    ): CameraPoint3250 {

        val r3250 =
            pose3250.rotationMatrixRowMajor3250

        val x3250 =
            r3250[0] * p3250.xMm3250 +
                    r3250[1] * p3250.yMm3250 +
                    r3250[2] * p3250.zMm3250 +
                    pose3250.txMm3250

        val y3250 =
            r3250[3] * p3250.xMm3250 +
                    r3250[4] * p3250.yMm3250 +
                    r3250[5] * p3250.zMm3250 +
                    pose3250.tyMm3250

        val z3250 =
            r3250[6] * p3250.xMm3250 +
                    r3250[7] * p3250.yMm3250 +
                    r3250[8] * p3250.zMm3250 +
                    pose3250.tzMm3250

        return CameraPoint3250(
            xMm3250 = x3250,
            yMm3250 = y3250,
            zMm3250 = z3250
        )
    }

    // ============================================================
    // Distorsión Android Camera2
    // ============================================================

    private fun distortNormalizedAndroid3250(
        x3250: Double,
        y3250: Double,
        distortionAndroid3250: DoubleArray
    ): Pair<Double, Double> {

        if (distortionAndroid3250.size < 5) {
            return x3250 to y3250
        }

        val k13250 =
            distortionAndroid3250[0]

        val k23250 =
            distortionAndroid3250[1]

        val k33250 =
            distortionAndroid3250[2]

        val p13250 =
            distortionAndroid3250[3]

        val p23250 =
            distortionAndroid3250[4]

        val r23250 =
            x3250 * x3250 +
                    y3250 * y3250

        val r43250 =
            r23250 * r23250

        val r63250 =
            r43250 * r23250

        val radial3250 =
            1.0 +
                    k13250 * r23250 +
                    k23250 * r43250 +
                    k33250 * r63250

        val xd3250 =
            x3250 * radial3250 +
                    p13250 *
                    (2.0 * x3250 * y3250) +
                    p23250 *
                    (r23250 +
                            2.0 *
                            x3250 *
                            x3250)

        val yd3250 =
            y3250 * radial3250 +
                    p23250 *
                    (2.0 * x3250 * y3250) +
                    p13250 *
                    (r23250 +
                            2.0 *
                            y3250 *
                            y3250)

        return xd3250 to yd3250
    }

    // ============================================================
    // Validaciones
    // ============================================================

    private fun isCameraModelValid3250(
        camera3250: CameraModel3250
    ): Boolean {

        if (
            !camera3250.fxPx3250.isFinite() ||
            !camera3250.fyPx3250.isFinite() ||
            !camera3250.cxPx3250.isFinite() ||
            !camera3250.cyPx3250.isFinite() ||
            !camera3250.skewPx3250.isFinite()
        ) {
            return false
        }

        if (
            camera3250.fxPx3250 <= 0.0 ||
            camera3250.fyPx3250 <= 0.0
        ) {
            return false
        }

        if (
            camera3250.distortionAndroid3250.any {
                !it.isFinite()
            }
        ) {
            return false
        }

        return true
    }

    private fun isPoseValid3250(
        pose3250: Pose3250
    ): Boolean {

        if (
            pose3250.rotationMatrixRowMajor3250.size != 9
        ) {
            return false
        }

        if (
            pose3250.rotationMatrixRowMajor3250.any {
                !it.isFinite()
            }
        ) {
            return false
        }

        if (
            !pose3250.txMm3250.isFinite() ||
            !pose3250.tyMm3250.isFinite() ||
            !pose3250.tzMm3250.isFinite()
        ) {
            return false
        }

        return true
    }

    // ============================================================
    // Resultado inválido común
    // ============================================================

    private fun invalidResult3250(
        sourcePtsMm3250: List<PointF>,
        curveBase3250: Double,
        radiusCurveMm3250: Double = Double.NaN,
        supportHalfWidthMm3250: Double = Double.NaN,
        cameraValid3250: Boolean,
        poseValid3250: Boolean,
        reason3250: String
    ): Result3250 {

        return Result3250(
            sourcePtsMm3250 =
                sourcePtsMm3250,
            points3D3250 =
                emptyList(),
            cameraPoints3250 =
                emptyList(),
            projectedPtsPx3250 =
                emptyList(),
            audit3250 =
                Audit3250(
                    authority3250 = false,
                    curveBase3250 =
                        curveBase3250,
                    radiusCurveMm3250 =
                        radiusCurveMm3250,
                    supportHalfWidthMm3250 =
                        supportHalfWidthMm3250,
                    zMaxMm3250 =
                        Double.NaN,
                    minCameraDepthMm3250 =
                        Double.NaN,
                    maxCameraDepthMm3250 =
                        Double.NaN,
                    projectedInsideImageCount3250 = 0,
                    projectedOutsideImageCount3250 = 0,
                    totalProjectedCount3250 = 0,
                    cameraModelValid3250 =
                        cameraValid3250,
                    poseValid3250 =
                        poseValid3250,
                    valid3250 = false,
                    reason3250 =
                        reason3250
                )
        )
    }
}

