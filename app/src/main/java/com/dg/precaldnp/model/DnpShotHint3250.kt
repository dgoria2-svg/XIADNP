package com.dg.precaldnp.model

import android.graphics.PointF
import android.graphics.RectF

enum class WorkEye3250 {
    RIGHT_OD,
    LEFT_OI
}

/** Ojos presentes para MEDICION; independiente del aro/BOX de captura. */
enum class EyePresence3250 {
    BOTH,
    OD_ONLY,
    OI_ONLY
}

/**
 * Snapshot al momento del disparo en coordenadas PREVIEWVIEW.
 */
data class DnpShotHint3250(
    val previewWidth: Int,
    val previewHeight: Int,

    // Cajas dibujadas (REALES). Si no dibujaste una, queda null.
    val leftBoxPreview: RectF?,
    val rightBoxPreview: RectF?,

    // Flags de autenticidad de cajas
    val leftBoxReal3250: Boolean = true,
    val rightBoxReal3250: Boolean = true,

    // ROIs para buscar pupilas (pueden existir aunque falte la box real)
    val leftPupilRoiPreview: RectF? = null,
    val rightPupilRoiPreview: RectF? = null,
    val leftPupilRoiEstimated3250: Boolean = false,
    val rightPupilRoiEstimated3250: Boolean = false,

    val pupilLeftPreview: PointF? = null,
    val pupilRightPreview: PointF? = null,


    val midlineXPreview3250: Float? = null,
    val midlineEstimated3250: Boolean = false,

    val pxPerMmFace3250: Float = Float.NaN,


    // Debug/robustez
    val rotationDegPreview3250: Int = 0,   // 0/90/180/270 si querés guardarlo
    val isMirrored3250: Boolean = false,   // false en back camera

    // Ojo de trabajo: por defecto OD
    val workEye3250: WorkEye3250 = WorkEye3250.RIGHT_OD,

    // En ausencia de un ojo, no declarar la pupila estimada como real.
    val eyePresence3250: EyePresence3250 = EyePresence3250.BOTH
)
