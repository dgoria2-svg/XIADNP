package com.dg.precaldnp.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PointF
import android.util.Log
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker.FaceLandmarkerOptions
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import java.io.Closeable
import kotlin.math.abs
import kotlin.math.hypot

// ------------------------------
// Result
// ------------------------------
data class DnpMeasurementResult3250(
    val leftIrisCenterPx: PointF,
    val rightIrisCenterPx: PointF,
    val distancePx: Float,
    val distanceMm: Float?,
    val hasScale3250: Boolean,
    val pxPerMmUsed3250: Float?,
    val landmarksCount: Int,
    val timestampMs: Long,
    val noseTipPx: PointF? = null,
    val mouthCenterPx: PointF? = null,
    val midlineXpx: Float? = null,
    val midlineApx: PointF? = null,
    val midlineBpx: PointF? = null,
    val leftBrowBottomYpx: Float? = null,
    val rightBrowBottomYpx: Float? = null,
    val maskPolysGlobal3250: List<List<PointF>>? = null,
    val eyeEllipsesGlobal3250: List<EyeEllipseMask3250>? = null,
    val leftBrowPtsPx3250: List<PointF>? = null,
    val rightBrowPtsPx3250: List<PointF>? = null,
    val eyePolysFineGlobal3250: List<List<PointF>> = emptyList(),
    val eyeHardPolysGlobal3250: List<List<PointF>> = emptyList(),
    val browPolysFineGlobal3250: List<List<PointF>> = emptyList(),
    val nosePolyFineGlobal3250: List<PointF> = emptyList(),
    val mouthPolyFineGlobal3250: List<PointF> = emptyList(),
    val faceOvalFineGlobal3250: List<PointF> = emptyList(),
    val leftFaceSideFineGlobal3250: List<PointF> = emptyList(),
    val rightFaceSideFineGlobal3250: List<PointF> = emptyList(),
    val earPolysFineGlobal3250: List<List<PointF>> = emptyList(),
    val leftIrisDiameterPx3250: Float? = null,
    val rightIrisDiameterPx3250: Float? = null,
    val faceDepthAudit3250: FaceDepthAudit3250? = null,
    // Paired anatomical cheek candidates, landmark order [50, 280]. Not a skin/material classifier.
    val cheekPromptPointsGlobal3250: List<PointF> = emptyList(),
    // Mean-5 audit and native centers share the exact same native-index pairing.
    val irisCentralPointsGlobal3250: List<PointF> = emptyList(),
    val irisCentralIndices3250: List<Int> = emptyList(),
    val irisMean5PointsGlobal3250: List<PointF> = emptyList(),
    val nearPoints3250: Map<Int, DoubleArray> = emptyMap()
)

class IrisDnpLandmarker3250(
    context: Context,
    private val pxPerMm3250: Float? = null,
    private val runningMode3250: RunningMode = RunningMode.IMAGE,
    private val collectNear3250: Boolean = false
) : Closeable {

    companion object {
        private const val TAG = "IrisDnpLandmarker3250"
        private const val MODEL_ASSET = "face_landmarker.task"

        private val LEFT_IRIS = intArrayOf(468, 469, 470, 471, 472)
        private val RIGHT_IRIS = intArrayOf(473, 474, 475, 476, 477)

        private val LEFT_BROW_FULL = intArrayOf(
            70, 63, 105, 66, 107,
            55, 65, 52, 53, 46
        )

        private val RIGHT_BROW_FULL = intArrayOf(
            336, 296, 334, 293, 300,
            276, 283, 282, 295, 285
        )

        private val LEFT_EYE = intArrayOf(
            33, 7, 163, 144, 145, 153, 154, 155,
            133, 173, 157, 158, 159, 160, 161, 246
        )

        private val RIGHT_EYE = intArrayOf(
            263, 249, 390, 373, 374, 380, 381, 382,
            362, 398, 384, 385, 386, 387, 388, 466
        )

        private val FACE_OVAL_3250 = intArrayOf(
            10, 338, 297, 332, 284, 251, 389, 356,
            454, 323, 361, 288, 397, 365, 379, 378,
            400, 377, 152, 148, 176, 149, 150, 136,
            172, 58, 132, 93, 234, 127, 162, 21,
            54, 103, 67, 109
        )

        private val MOUTH_OUTER_3250 = intArrayOf(
            61, 146, 91, 181, 84, 17,
            314, 405, 321, 375, 291,
            409, 270, 269, 267, 0,
            37, 39, 40, 185
        )

        /*
         * Región nasal agresiva.
         * IMPORTANTE:
         * no se cierra en el orden de índices; se convierte en convex hull.
         * Así evitamos el polígono cruzado que teníamos con NOSE_FULL.
         */
        private val NOSE_REGION_3250 = intArrayOf(
            168, 6, 197, 195, 5, 4,
            1, 19, 94, 2,
            98, 97,
            326, 327, 294, 278, 344, 440, 275,
            45, 220, 115, 48, 64
        )

        /*
         * NO son landmarks reales de oreja.
         * Son bandas laterales del face oval y se entregan como regiones
         * agresivas para que la máscara posterior pueda borrar sien/lateral.
         */
        private val LEFT_FACE_SIDE_3250 = intArrayOf(
            127, 234, 93, 132, 58, 172, 136, 150,
            149, 176, 148, 152
        )

        private val RIGHT_FACE_SIDE_3250 = intArrayOf(
            356, 454, 323, 361, 288, 397, 365, 379,
            378, 400, 377, 152
        )

        private const val IDX_NOSE_TIP = 1
        private const val IDX_UPPER_LIP = 13
        private const val IDX_LOWER_LIP = 14
        private const val IDX_NOSE_BRIDGE = 168
        private const val IDX_CHIN = 152

        private val LEFT_BROW = intArrayOf(
            70, 63, 105, 66, 107,
            55, 65, 52, 53, 46
        )

        private val RIGHT_BROW = intArrayOf(
            300, 293, 334, 296, 336,
            285, 295, 282, 283, 276
        )

        private fun maxIdx(vararg arrays: IntArray): Int {
            var m = 0
            for (arr in arrays) {
                for (v in arr) {
                    if (v > m) m = v
                }
            }
            return m
        }

        private val MAX_IDX_NEEDED = maxIdx(
            LEFT_IRIS,
            RIGHT_IRIS,
            LEFT_EYE,
            RIGHT_EYE,
            LEFT_BROW_FULL,
            RIGHT_BROW_FULL,
            NOSE_REGION_3250,
            MOUTH_OUTER_3250,
            FACE_OVAL_3250,
            LEFT_FACE_SIDE_3250,
            RIGHT_FACE_SIDE_3250,
            intArrayOf(
                IDX_NOSE_TIP,
                IDX_UPPER_LIP,
                IDX_LOWER_LIP,
                IDX_NOSE_BRIDGE,
                IDX_CHIN
            )
        )
    }

    private val landmarker: FaceLandmarker

    init {
        val baseOptions = BaseOptions.builder()
            .setModelAssetPath(MODEL_ASSET)
            .build()

        val options = FaceLandmarkerOptions.builder()
            .setBaseOptions(baseOptions)
            .setNumFaces(1)
            .setOutputFacialTransformationMatrixes(true)
            .setMinFaceDetectionConfidence(0.6f)
            .setMinFacePresenceConfidence(0.6f)
            .setMinTrackingConfidence(0.6f)
            .setRunningMode(runningMode3250)
            .build()

        landmarker = FaceLandmarker.createFromOptions(context, options)
    }

    fun estimateDnp(
        bitmap: Bitmap,
        timestampMs: Long = 0L,
        pxPerMmOverride3250: Float? = null
    ): DnpMeasurementResult3250? {

        val mpImage: MPImage = BitmapImageBuilder(bitmap).build()

        val result: FaceLandmarkerResult = try {
            when (runningMode3250) {
                RunningMode.IMAGE ->
                    landmarker.detect(
                        mpImage
                    )

                RunningMode.VIDEO ->
                    landmarker.detectForVideo(
                        mpImage,
                        timestampMs
                    )

                RunningMode.LIVE_STREAM ->
                    throw IllegalStateException(
                        "estimateDnp does not support LIVE_STREAM"
                    )
            }
        } catch (t: Throwable) {
            Log.e(
                TAG,
                "FaceLandmarker mode=$runningMode3250",
                t
            )
            return null
        }

        val faces = result.faceLandmarks()
        if (faces.isEmpty()) return null

        val landmarks = faces[0]

        if (landmarks.size <= MAX_IDX_NEEDED) {
            Log.w(
                TAG,
                "Muy pocos landmarks (${landmarks.size}) need>${MAX_IDX_NEEDED}"
            )
            return null
        }

        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()

        // ---------- IRIS ----------
        val leftCenterNorm = irisCenter(landmarks, LEFT_IRIS)
        val rightCenterNorm = irisCenter(landmarks, RIGHT_IRIS)

        var leftIrisDiameterPx3250 =
            irisHorizontalDiameterPx3250(
                landmarks = landmarks,
                rightEdgeIndex3250 = 469,
                leftEdgeIndex3250 = 471,
                w3250 = w,
                h3250 = h
            )

        var rightIrisDiameterPx3250 =
            irisHorizontalDiameterPx3250(
                landmarks = landmarks,
                rightEdgeIndex3250 = 474,
                leftEdgeIndex3250 = 476,
                w3250 = w,
                h3250 = h
            )

        val firstMean5=PointF(leftCenterNorm.x*w,leftCenterNorm.y*h)
        val secondMean5=PointF(rightCenterNorm.x*w,rightCenterNorm.y*h)
        // Native iris centers are the requested 2D measurement origin.
        // Mean of all five points is retained only for auditing the displacement.
        var leftIrisPx=PointF(landmarks[468].x()*w,landmarks[468].y()*h)
        var rightIrisPx=PointF(landmarks[473].x()*w,landmarks[473].y()*h)

        // Orden visual izquierda -> derecha. Pair diagnostics with this exact swap.
        val swapIrises3250 = leftIrisPx.x > rightIrisPx.x
        val mean5Points3250=if(swapIrises3250)listOf(secondMean5,firstMean5)else listOf(firstMean5,secondMean5)
        val centralIndices3250 = if (swapIrises3250) listOf(473,468) else listOf(468,473)
        val centralPoints3250 = centralIndices3250.map { index ->
            PointF(landmarks[index].x()*w,landmarks[index].y()*h)
        }
        if (swapIrises3250) {
            val t = leftIrisPx
            leftIrisPx = rightIrisPx
            rightIrisPx = t

            val td3250 =
                leftIrisDiameterPx3250

            leftIrisDiameterPx3250 =
                rightIrisDiameterPx3250

            rightIrisDiameterPx3250 =
                td3250
        }

        // Auditoria Z pasiva. La orientacion de los indices se valida por X,
        // igual que el resultado 2D; nunca alimenta una metrica oficial.
        val firstIrisZ3250 = landmarks[468].z()
        val secondIrisZ3250 = landmarks[473].z()
        val firstIsVisualLeft3250 =
            landmarks[468].x() <= landmarks[473].x()
        // Wide face references: temples, bridge, chin, nose and irises.
        // These are normalized-image proxies, NOT calibrated camera pose.
        val faceLeft3250=landmarks[234]
        val faceRight3250=landmarks[454]
        val faceWidth3250=kotlin.math.abs(faceRight3250.x()-faceLeft3250.x())
        val zSpread3250=faceRight3250.z()-faceLeft3250.z()
        val forehead3250=landmarks[10]
        val chin3250=landmarks[IDX_CHIN]
        val height3250=kotlin.math.abs(chin3250.y()-forehead3250.y())
        val pitchProxy3250=if(height3250>0.01f)
            Math.toDegrees(kotlin.math.atan2(
                (chin3250.z()-forehead3250.z()).toDouble(),height3250.toDouble())).toFloat()
            else Float.NaN
        val yawProxy3250=if(faceWidth3250>0.01f)
            Math.toDegrees(kotlin.math.atan2(zSpread3250.toDouble(),
                faceWidth3250.toDouble())).toFloat() else Float.NaN
        val rollProxy3250=Math.toDegrees(kotlin.math.atan2(
            (rightIrisPx.y-leftIrisPx.y).toDouble(),
            (rightIrisPx.x-leftIrisPx.x).toDouble())).toFloat()
        val widePoseValid3250=listOf(yawProxy3250,pitchProxy3250,
            rollProxy3250,faceWidth3250).all{it.isFinite()} &&
            faceWidth3250>0.1f && height3250>0.1f
        // MediaPipe returns the canonical-face pose matrix in COLUMN-MAJOR
        // order. Decompose its 3x3 rotation, independently of normalized Z.
        val poseMatrix3250=result.facialTransformationMatrixes()
            .orElse(emptyList()).firstOrNull()
        val matrixValid3250=poseMatrix3250!=null &&
            poseMatrix3250.size==16 && poseMatrix3250.all{it.isFinite()}
        val matrixYaw3250=if(matrixValid3250)
            Math.toDegrees(kotlin.math.atan2(
                poseMatrix3250!![8].toDouble(),poseMatrix3250!![10].toDouble())).toFloat()
            else Float.NaN
        val matrixPitch3250=if(matrixValid3250)
            Math.toDegrees(kotlin.math.asin(
                (-poseMatrix3250!![9]).coerceIn(-1f,1f).toDouble())).toFloat()
            else Float.NaN
        val matrixRoll3250=if(matrixValid3250)
            Math.toDegrees(kotlin.math.atan2(
                poseMatrix3250!![1].toDouble(),poseMatrix3250!![5].toDouble())).toFloat()
            else Float.NaN
        val faceDepthAudit3250 = FaceDepthAudit3250.fromRaw3250(
            noseZ3250 = landmarks[IDX_NOSE_TIP].z(),
            bridgeZ3250 = landmarks[IDX_NOSE_BRIDGE].z(),
            visualLeftIrisZ3250 = if (firstIsVisualLeft3250) firstIrisZ3250 else secondIrisZ3250,
            visualRightIrisZ3250 = if (firstIsVisualLeft3250) secondIrisZ3250 else firstIrisZ3250,
            timestampMs3250 = timestampMs
        ).copy(yawProxyDeg3250=yawProxy3250,
            pitchProxyDeg3250=pitchProxy3250,rollDeg3250=rollProxy3250,
            faceWidthNorm3250=faceWidth3250,
            zNearFarProxy3250=zSpread3250,
            poseReferencesValid3250=widePoseValid3250,
            matrixYawDeg3250=matrixYaw3250,
            matrixPitchDeg3250=matrixPitch3250,
            matrixRollDeg3250=matrixRoll3250,
            matrixPoseValid3250=matrixValid3250)
        if (true) {
            Log.d(TAG, faceDepthAudit3250.logLine3250())
        }

        val distPxH = abs(rightIrisPx.x - leftIrisPx.x)
        val irisY = (leftIrisPx.y + rightIrisPx.y) * 0.5f

        fun browBottom(indices: IntArray): Float =
            indices.maxOf { landmarks[it].y() * h }

        fun browCenterX(indices: IntArray): Float =
            indices.map { landmarks[it].x() }.average().toFloat() * w

        // ---------- NARIZ / BOCA -> MIDLINE ----------
        var noseTipPx: PointF? = null
        var mouthCenterPx: PointF? = null
        var midlineXpx: Float? = null
        var midlineApx: PointF? = null
        var midlineBpx: PointF? = null

        try {
            val lmNose = landmarks[IDX_NOSE_TIP]
            val lmUp = landmarks[IDX_UPPER_LIP]
            val lmLo = landmarks[IDX_LOWER_LIP]

            val noseTip = PointF(
                lmNose.x() * w,
                lmNose.y() * h
            )

            val mouthC = PointF(
                ((lmUp.x() + lmLo.x()) * 0.5f) * w,
                ((lmUp.y() + lmLo.y()) * 0.5f) * h
            )

            noseTipPx = noseTip
            mouthCenterPx = mouthC

            val pts = ArrayList<PointF>(4)
            pts += noseTip
            pts += mouthC

            landmarks.getOrNull(IDX_NOSE_BRIDGE)
                ?.let { lm ->
                    pts += PointF(
                        lm.x() * w,
                        lm.y() * h
                    )
                }

            landmarks.getOrNull(IDX_CHIN)
                ?.let { lm ->
                    pts += PointF(
                        lm.x() * w,
                        lm.y() * h
                    )
                }

            val ab = fitLineXonY3250(pts)

            if (ab != null) {
                val (a0, b0) = ab
                var xMid = xAtY3250(a0, b0, irisY)

                val lo = leftIrisPx.x + 6f
                val hi = rightIrisPx.x - 6f

                if (hi > lo) {
                    xMid = xMid.coerceIn(lo, hi)
                }

                val bAdj = xMid - a0 * irisY

                val dxOverH = a0 * h
                val slopeOk =
                    dxOverH.isFinite() &&
                            abs(dxOverH) <= (w * 0.75f)

                if (slopeOk) {
                    midlineApx =
                        PointF(
                            xAtY3250(a0, bAdj, 0f),
                            0f
                        )

                    midlineBpx =
                        PointF(
                            xAtY3250(a0, bAdj, h),
                            h
                        )

                    midlineXpx = xMid
                } else {
                    midlineXpx = xMid
                    midlineApx = PointF(xMid, 0f)
                    midlineBpx = PointF(xMid, h)
                }
            } else {
                val xMid0 =
                    (
                            lmNose.x() +
                                    (lmUp.x() + lmLo.x()) * 0.5f
                            ) * 0.5f * w

                val xMid =
                    xMid0.coerceIn(
                        0f,
                        w - 1f
                    )

                midlineXpx = xMid
                midlineApx = PointF(xMid, 0f)
                midlineBpx = PointF(xMid, h)
            }
        } catch (_: Throwable) {
            // caller hace fallback
        }

        // ---------- CEJAS ----------
        val leftBrowPts =
            ptsPxFromIdx3250(
                landmarks,
                LEFT_BROW,
                w,
                h
            )

        val rightBrowPts =
            ptsPxFromIdx3250(
                landmarks,
                RIGHT_BROW,
                w,
                h
            )

        val browLeftPtsOrdered: List<PointF>
        val browRightPtsOrdered: List<PointF>

        if (browCenterX(LEFT_BROW) <= browCenterX(RIGHT_BROW)) {
            browLeftPtsOrdered = leftBrowPts
            browRightPtsOrdered = rightBrowPts
        } else {
            browLeftPtsOrdered = rightBrowPts
            browRightPtsOrdered = leftBrowPts
        }

        var lb = browBottom(LEFT_BROW)
        var rb = browBottom(RIGHT_BROW)

        if (browCenterX(LEFT_BROW) > browCenterX(RIGHT_BROW)) {
            val t = lb
            lb = rb
            rb = t
        }

        val margin = 6f

        val leftBrow =
            lb.takeIf {
                it.isFinite() &&
                        it < irisY - margin
            }

        val rightBrow =
            rb.takeIf {
                it.isFinite() &&
                        it < irisY - margin
            }

        // ---------- OJOS / CEJAS ----------
        val eyes =
            buildEyeEllipsesGlobal3250(
                landmarks,
                w,
                h
            )

        val eyePolysFineGlobal3250 =
            listOf(
                closePoly3250(
                    ptsPxFromIdx3250(
                        landmarks,
                        LEFT_EYE,
                        w,
                        h
                    )
                ),
                closePoly3250(
                    ptsPxFromIdx3250(
                        landmarks,
                        RIGHT_EYE,
                        w,
                        h
                    )
                )
            ).filter {
                it.size >= 3
            }
        /*
         * OJO HARD:
         *
         * El contorno fino del ojo no alcanza para eliminar:
         * - párpado superior
         * - párpado inferior
         * - pliegue/sombra palpebral inmediata
         *
         * Se expande principalmente en Y.
         *
         * IMPORTANTE:
         * todavía NO incluye ceja.
         */
        val eyeHardPolysGlobal3250 =
            eyePolysFineGlobal3250
                .map { eyePoly3250 ->
                    expandPoly3250(
                        pts3250 = eyePoly3250,
                        scaleX3250 = 1.18f,
                        scaleY3250 = 1.55f
                    )
                }
                .filter {
                    it.size >= 3
                }

        val browPolysFineGlobal3250 =
            listOf(
                closePoly3250(
                    ptsPxFromIdx3250(
                        landmarks,
                        LEFT_BROW_FULL,
                        w,
                        h
                    )
                ),
                closePoly3250(
                    ptsPxFromIdx3250(
                        landmarks,
                        RIGHT_BROW_FULL,
                        w,
                        h
                    )
                )
            ).filter {
                it.size >= 3
            }

        // ---------- ANATOMÍA AGRESIVA ----------
        val nosePolyFineGlobal3250 =
            convexHull3250(
                ptsPxFromIdx3250(
                    landmarks,
                    NOSE_REGION_3250,
                    w,
                    h
                )
            )

        val mouthPolyFineGlobal3250 =
            closePoly3250(
                ptsPxFromIdx3250(
                    landmarks,
                    MOUTH_OUTER_3250,
                    w,
                    h
                )
            )

        val faceOvalFineGlobal3250 =
            closePoly3250(
                ptsPxFromIdx3250(
                    landmarks,
                    FACE_OVAL_3250,
                    w,
                    h
                )
            )

        val leftFaceSideFineGlobal3250 =
            ptsPxFromIdx3250(
                landmarks,
                LEFT_FACE_SIDE_3250,
                w,
                h
            )

        val rightFaceSideFineGlobal3250 =
            ptsPxFromIdx3250(
                landmarks,
                RIGHT_FACE_SIDE_3250,
                w,
                h
            )
        /*
         * Compatibilidad temporal con el pipeline existente.
         * earPolysFineGlobal3250 YA NO representa una oreja real.
         * Son bandas laterales agresivas de la cara.
         */
        val earPolysFineGlobal3250 =
            listOf(
                leftFaceSideFineGlobal3250,
                rightFaceSideFineGlobal3250
            ).filter {
                it.size >= 3
            }

        // ---------- ESCALA ----------
        val scale =
            pxPerMmOverride3250
                ?: pxPerMm3250

        val distMm =
            scale
                ?.takeIf { it > 0f }
                ?.let { distPxH / it }

        val hasScale =
            scale != null &&
                    scale > 0f

        // legacy/debug
        val maskPolys =
            buildMaskPolysGlobal3250(
                landmarks,
                w,
                h
            )

        Log.d(
            TAG,
            "ANATOMY_LANDMARKS3250 " +
                    "eyesFine=${eyePolysFineGlobal3250.size} " +
                    "eyesHard=${eyeHardPolysGlobal3250.size} " +
                    "brows=${browPolysFineGlobal3250.size} " +
                    "nosePts=${nosePolyFineGlobal3250.size} " +
                    "mouthPts=${mouthPolyFineGlobal3250.size} " +
                    "faceOvalPts=${faceOvalFineGlobal3250.size} " +
                    "leftFaceSidePts=${leftFaceSideFineGlobal3250.size} " +
                    "rightFaceSidePts=${rightFaceSideFineGlobal3250.size}"
        )

        return DnpMeasurementResult3250(
            irisMean5PointsGlobal3250 = mean5Points3250,
            nearPoints3250 = if (collectNear3250 && runningMode3250 == RunningMode.IMAGE)
                NearAnatomy3250.sampled.associateWith { id ->
                    val p = landmarks[id]
                    doubleArrayOf((p.x()*w).toDouble(), (p.y()*h).toDouble(), (p.z()*w).toDouble())
                } else emptyMap(),
            irisCentralPointsGlobal3250 = centralPoints3250,
            irisCentralIndices3250 = centralIndices3250,
            leftIrisCenterPx = leftIrisPx,
            rightIrisCenterPx = rightIrisPx,
            distancePx = distPxH,
            distanceMm = distMm,
            hasScale3250 = hasScale,
            pxPerMmUsed3250 = scale,
            landmarksCount = landmarks.size,
            timestampMs = timestampMs,
            noseTipPx = noseTipPx,
            mouthCenterPx = mouthCenterPx,
            midlineXpx = midlineXpx,
            midlineApx = midlineApx,
            midlineBpx = midlineBpx,
            eyeEllipsesGlobal3250 = eyes,
            maskPolysGlobal3250 = maskPolys,
            leftBrowBottomYpx = leftBrow,
            rightBrowBottomYpx = rightBrow,
            leftBrowPtsPx3250 = browLeftPtsOrdered,
            rightBrowPtsPx3250 = browRightPtsOrdered,
            eyePolysFineGlobal3250 = eyePolysFineGlobal3250,
            eyeHardPolysGlobal3250 = eyeHardPolysGlobal3250,
            browPolysFineGlobal3250 = browPolysFineGlobal3250,
            nosePolyFineGlobal3250 = nosePolyFineGlobal3250,
            mouthPolyFineGlobal3250 = mouthPolyFineGlobal3250,
            faceOvalFineGlobal3250 = faceOvalFineGlobal3250,
            leftFaceSideFineGlobal3250 = leftFaceSideFineGlobal3250,
            rightFaceSideFineGlobal3250 = rightFaceSideFineGlobal3250,
            earPolysFineGlobal3250 = earPolysFineGlobal3250,
            leftIrisDiameterPx3250 = leftIrisDiameterPx3250,
            rightIrisDiameterPx3250 = rightIrisDiameterPx3250,
            faceDepthAudit3250 = faceDepthAudit3250,
            cheekPromptPointsGlobal3250 = listOf(
                lmPx(landmarks[50], w, h),
                lmPx(landmarks[280], w, h)
            )
        )
    }

    private fun irisHorizontalDiameterPx3250(
        landmarks: List<NormalizedLandmark>,
        rightEdgeIndex3250: Int,
        leftEdgeIndex3250: Int,
        w3250: Float,
        h3250: Float
    ): Float? {

        val right3250 =
            landmarks.getOrNull(
                rightEdgeIndex3250
            ) ?: return null

        val left3250 =
            landmarks.getOrNull(
                leftEdgeIndex3250
            ) ?: return null

        val dx3250 =
            (
                    right3250.x() -
                            left3250.x()
                    ) * w3250

        val dy3250 =
            (
                    right3250.y() -
                            left3250.y()
                    ) * h3250

        val diameter3250 =
            hypot(
                dx3250.toDouble(),
                dy3250.toDouble()
            ).toFloat()

        return diameter3250
            .takeIf {
                it.isFinite() &&
                        it > 1f
            }
    }

    private fun irisCenter(
        landmarks: List<NormalizedLandmark>,
        indices: IntArray
    ): PointF {

        var sx = 0f
        var sy = 0f

        for (i in indices) {
            sx += landmarks[i].x()
            sy += landmarks[i].y()
        }

        val inv =
            1f / indices.size

        return PointF(
            sx * inv,
            sy * inv
        )
    }

    private fun buildMaskPolysGlobal3250(
        landmarks: List<NormalizedLandmark>,
        w: Float,
        h: Float
    ): List<List<PointF>> {

        fun ptsFromIdx(
            idx: IntArray
        ): List<PointF> =
            idx.map {
                val lm = landmarks[it]
                PointF(
                    lm.x() * w,
                    lm.y() * h
                )
            }

        fun expandPoly3250(
            pts: List<PointF>,
            scaleX: Float,
            scaleY: Float
        ): List<PointF> {

            if (pts.size < 3) {
                return pts
            }

            val cx =
                pts.map {
                    it.x
                }.average().toFloat()

            val cy =
                pts.map {
                    it.y
                }.average().toFloat()

            return pts.map { p ->
                PointF(
                    cx +
                            (p.x - cx) *
                            scaleX,

                    cy +
                            (p.y - cy) *
                            scaleY
                )
            }
        }

        val out =
            ArrayList<List<PointF>>(8)

        out +=
            closePoly3250(
                expandPoly3250(
                    ptsFromIdx(LEFT_EYE),
                    1.28f,
                    1.55f
                )
            )

        out +=
            closePoly3250(
                expandPoly3250(
                    ptsFromIdx(RIGHT_EYE),
                    1.28f,
                    1.55f
                )
            )

        out +=
            closePoly3250(
                expandPoly3250(
                    ptsFromIdx(LEFT_BROW_FULL),
                    1.18f,
                    1.80f
                )
            )

        out +=
            closePoly3250(
                expandPoly3250(
                    ptsFromIdx(RIGHT_BROW_FULL),
                    1.18f,
                    1.80f
                )
            )

        out +=
            convexHull3250(
                ptsFromIdx(
                    NOSE_REGION_3250
                )
            )

        out +=
            closePoly3250(
                ptsFromIdx(
                    MOUTH_OUTER_3250
                )
            )

        return out.filter {
            it.size >= 3
        }
    }

    private fun fitLineXonY3250(
        points: List<PointF>
    ): Pair<Float, Float>? {

        if (points.size < 2) {
            return null
        }

        var sumY = 0.0
        var sumX = 0.0
        var sumYY = 0.0
        var sumYX = 0.0

        for (p in points) {
            val y = p.y.toDouble()
            val x = p.x.toDouble()

            sumY += y
            sumX += x
            sumYY += y * y
            sumYX += y * x
        }

        val n =
            points.size.toDouble()

        val denom =
            n * sumYY -
                    sumY * sumY

        if (abs(denom) < 1e-6) {
            val b =
                (sumX / n)
                    .toFloat()

            return 0f to b
        }

        val a =
            (
                    (
                            n * sumYX -
                                    sumY * sumX
                            ) / denom
                    ).toFloat()

        val b =
            (
                    (
                            sumX -
                                    a * sumY
                            ) / n
                    ).toFloat()

        return a to b
    }

    private fun xAtY3250(
        a: Float,
        b: Float,
        y: Float
    ): Float =
        a * y + b

    override fun close() {
        try {
            landmarker.close()
        } catch (_: Throwable) {
        }
    }

    private fun lmPx(
        lm: NormalizedLandmark,
        w: Float,
        h: Float
    ): PointF =
        PointF(
            lm.x() * w,
            lm.y() * h
        )

    private fun buildEyeEllipsesGlobal3250(
        landmarks: List<NormalizedLandmark>,
        w: Float,
        h: Float
    ): List<EyeEllipseMask3250> {

        fun ellipseFrom(
            idx: IntArray
        ): EyeEllipseMask3250 {

            var minX = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY

            for (i in idx) {
                val p =
                    lmPx(
                        landmarks[i],
                        w,
                        h
                    )

                if (p.x < minX) minX = p.x
                if (p.x > maxX) maxX = p.x
                if (p.y < minY) minY = p.y
                if (p.y > maxY) maxY = p.y
            }

            val cx =
                (minX + maxX) * 0.5f

            val cy =
                (minY + maxY) * 0.5f

            val rx =
                (
                        (maxX - minX) *
                                0.5f
                        ).coerceAtLeast(6f)

            val ry =
                (
                        (maxY - minY) *
                                0.5f
                        ).coerceAtLeast(6f)

            return EyeEllipseMask3250(
                centerPx = PointF(cx, cy),
                rxPx = rx,
                ryPx = ry,
                angleDeg = 0f
            )
        }

        return listOf(
            ellipseFrom(LEFT_EYE),
            ellipseFrom(RIGHT_EYE)
        )
    }
    private fun expandPoly3250(
        pts3250: List<PointF>,
        scaleX3250: Float,
        scaleY3250: Float
    ): List<PointF> {

        if (pts3250.size < 3) {
            return emptyList()
        }

        val cx3250 =
            pts3250
                .map { it.x }
                .average()
                .toFloat()

        val cy3250 =
            pts3250
                .map { it.y }
                .average()
                .toFloat()

        return closePoly3250(
            pts3250.map { p3250 ->
                PointF(
                    cx3250 +
                            (p3250.x - cx3250) *
                            scaleX3250,

                    cy3250 +
                            (p3250.y - cy3250) *
                            scaleY3250
                )
            }
        )
    }
    private fun closePoly3250(
        src3250: List<PointF>
    ): List<PointF> {

        if (src3250.size < 3) {
            return emptyList()
        }

        val first3250 =
            src3250.first()

        val last3250 =
            src3250.last()

        val alreadyClosed3250 =
            abs(first3250.x - last3250.x) < 0.5f &&
                    abs(first3250.y - last3250.y) < 0.5f

        return if (alreadyClosed3250) {
            src3250
        } else {
            src3250 +
                    PointF(
                        first3250.x,
                        first3250.y
                    )
        }
    }

    private fun convexHull3250(
        src3250: List<PointF>
    ): List<PointF> {

        val pts3250 =
            src3250
                .filter {
                    it.x.isFinite() &&
                            it.y.isFinite()
                }
                .distinctBy {
                    "${it.x}:${it.y}"
                }
                .sortedWith(
                    compareBy<PointF> {
                        it.x
                    }.thenBy {
                        it.y
                    }
                )

        if (pts3250.size < 3) {
            return closePoly3250(
                pts3250
            )
        }

        fun cross3250(
            o3250: PointF,
            a3250: PointF,
            b3250: PointF
        ): Float =
            (a3250.x - o3250.x) *
                    (b3250.y - o3250.y) -
                    (a3250.y - o3250.y) *
                    (b3250.x - o3250.x)

        val lower3250 =
            ArrayList<PointF>()

        for (p3250 in pts3250) {

            while (
                lower3250.size >= 2 &&
                cross3250(
                    lower3250[
                        lower3250.size - 2
                    ],
                    lower3250[
                        lower3250.size - 1
                    ],
                    p3250
                ) <= 0f
            ) {
                lower3250.removeAt(
                    lower3250.lastIndex
                )
            }

            lower3250 +=
                PointF(
                    p3250.x,
                    p3250.y
                )
        }

        val upper3250 =
            ArrayList<PointF>()

        for (i3250 in pts3250.indices.reversed()) {

            val p3250 =
                pts3250[i3250]

            while (
                upper3250.size >= 2 &&
                cross3250(
                    upper3250[
                        upper3250.size - 2
                    ],
                    upper3250[
                        upper3250.size - 1
                    ],
                    p3250
                ) <= 0f
            ) {
                upper3250.removeAt(
                    upper3250.lastIndex
                )
            }

            upper3250 +=
                PointF(
                    p3250.x,
                    p3250.y
                )
        }

        if (lower3250.isNotEmpty()) {
            lower3250.removeAt(
                lower3250.lastIndex
            )
        }

        if (upper3250.isNotEmpty()) {
            upper3250.removeAt(
                upper3250.lastIndex
            )
        }

        return closePoly3250(
            lower3250 +
                    upper3250
        )
    }

    private fun ptsPxFromIdx3250(
        landmarks: List<NormalizedLandmark>,
        indices: IntArray,
        w: Float,
        h: Float
    ): List<PointF> =
        indices.map { i ->
            val lm =
                landmarks[i]

            PointF(
                lm.x() * w,
                lm.y() * h
            )
        }
}


