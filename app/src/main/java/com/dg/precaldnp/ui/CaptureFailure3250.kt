package com.dg.precaldnp.ui

import androidx.annotation.StringRes
import com.dg.precaldnp.R

/**
 * Traduce los motivos técnicos de rechazo (los que aparecen en logcat) a un mensaje que le
 * diga al usuario qué pasó y qué cambiar en la próxima captura.
 */
enum class CaptureFailure3250(
    @StringRes val title3250: Int,
    @StringRes val body3250: Int
) {
    /** No aparecen las 4 marcas de las esquinas de la hoja. */
    MARKERS_NOT_FOUND(R.string.capture_fail_markers_title, R.string.capture_fail_markers_body),

    /** Las marcas están, pero a una distancia que no es la de la plantilla. */
    WRONG_PRINT_SCALE(R.string.capture_fail_scale_title, R.string.capture_fail_scale_body),

    /** Hoja muy inclinada, movida o fuera de foco: la geometría no es confiable. */
    TILTED_OR_BLURRY(R.string.capture_fail_tilt_title, R.string.capture_fail_tilt_body),

    /** El trazador encontró un reflejo fuerte en la zona del borde. */
    GLARE(R.string.capture_fail_glare_title, R.string.capture_fail_glare_body),

    /** La hoja estaba bien, pero no apareció el contorno cerrado del lente. */
    LENS_NOT_FOUND(R.string.capture_fail_lens_title, R.string.capture_fail_lens_body),

    /** Cualquier otra cosa (excepciones, OpenCV, etc.). */
    UNKNOWN(R.string.capture_fail_unknown_title, R.string.capture_fail_unknown_body);

    companion object {

        /** Motivo de TemplateGeometryRectifier3250 (etapa hoja/marcas). */
        fun fromGeometry3250(reason3250: String?): CaptureFailure3250 {
            val r3250 = reason3250.orEmpty()
            return when {
                r3250.startsWith("markers_not_found") -> MARKERS_NOT_FOUND
                r3250.startsWith("bad_target_span") -> WRONG_PRINT_SCALE
                "reject=circle100_conflict" in r3250 -> WRONG_PRINT_SCALE
                "reject=" in r3250 -> TILTED_OR_BLURRY
                r3250 == POSE_UNSOLVED3250 -> TILTED_OR_BLURRY
                else -> UNKNOWN
            }
        }

        /** Motivo del trazador (etapa lente). */
        fun fromTracer3250(reason3250: String?): CaptureFailure3250 =
            if (reason3250 == "lighting_error") GLARE else LENS_NOT_FOUND

        /** La geometría dio ok pero no se pudo resolver la pose de la cámara. */
        const val POSE_UNSOLVED3250 = "pose_unsolved"
    }
}
