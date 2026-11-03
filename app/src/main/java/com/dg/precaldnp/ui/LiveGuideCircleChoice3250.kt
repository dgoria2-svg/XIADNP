package com.dg.precaldnp.ui

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln

/**
 * Guía A4 en vivo: sólo candidatos Hough reales. Nunca interpola ni fabrica un círculo.
 * No participa en la calibración del JPEG, la escala de Precal ni los FIL.
 */
internal object LiveGuideCircleChoice3250 {
    // Acotar la búsqueda: antes admitía un radio 0.60..1.50 y hasta 1.50 radios de distancia.
    const val MIN_RADIUS_RATIO3250 = .75f
    const val MAX_RADIUS_RATIO3250 = 1.25f
    private const val MAX_CENTER_RADII3250 = .85f

    // Un círculo nuevo debe mantenerse coherente en fotogramas sucesivos.
    private const val MAX_STEP_CENTER_RADII3250 = .15f
    private const val MAX_STEP_RADIUS_REL3250 = .08f
    private const val REQUIRED_TRACK_FRAMES3250 = 3
    private const val TRACK_MAX_GAP_MS3250 = 2500L

    data class Circle3250(val x3250: Float, val y3250: Float, val radius3250: Float)

    private fun distance3250(a3250: Circle3250, b3250: Circle3250): Float =
        hypot(a3250.x3250 - b3250.x3250, a3250.y3250 - b3250.y3250)

    private fun candidatesInSearch3250(
        candidates3250: List<Circle3250>,
        target3250: Circle3250,
        width3250: Int,
        height3250: Int
    ): List<Circle3250> {
        require(width3250 > 0 && height3250 > 0 &&
            listOf(target3250.x3250, target3250.y3250, target3250.radius3250)
                .all { it.isFinite() } && target3250.radius3250 > 0f) {
            "LIVE_GUIDE_INVALID_SEARCH_PRIOR"
        }
        return candidates3250.filter { candidate3250 ->
            listOf(candidate3250.x3250, candidate3250.y3250, candidate3250.radius3250)
                .all { it.isFinite() } &&
                candidate3250.radius3250 > 0f &&
                candidate3250.radius3250 / target3250.radius3250 in
                    MIN_RADIUS_RATIO3250..MAX_RADIUS_RATIO3250 &&
                distance3250(candidate3250, target3250) / target3250.radius3250 <=
                    MAX_CENTER_RADII3250 &&
                candidate3250.x3250 - candidate3250.radius3250 >= 0f &&
                candidate3250.y3250 - candidate3250.radius3250 >= 0f &&
                candidate3250.x3250 + candidate3250.radius3250 < width3250 &&
                candidate3250.y3250 + candidate3250.radius3250 < height3250
        }
    }

    /** Sólo selección espacial, sin persistencia. La interfaz usa Tracker3250. */
    fun select3250(
        candidates3250: List<Circle3250>,
        target3250: Circle3250,
        width3250: Int,
        height3250: Int
    ): Circle3250? = candidatesInSearch3250(candidates3250, target3250, width3250, height3250)
        .minByOrNull { candidate3250 ->
            distance3250(candidate3250, target3250) / target3250.radius3250 +
                abs(ln(candidate3250.radius3250 / target3250.radius3250))
        }

    /**
     * Un único tracker para cada sesión del analizador. Si Hough salta a otro círculo,
     * NO mostrarlo ni anunciar alineación hasta acumular 3 detecciones compatibles.
     * Cualquier fotograma sin candidato elimina el lock; no se reutiliza el anterior.
     * Usar únicamente desde el hilo de ImageAnalysis.
     */
    class Tracker3250 {
        private var last3250: Circle3250? = null
        private var lastTarget3250: Circle3250? = null
        private var lastFrameAt3250: Long = -1L
        private var frameW3250 = 0
        private var frameH3250 = 0
        var consistentFrames3250: Int = 0
            private set
        var state3250: String = "SEARCHING"
            private set

        fun reset3250(reason3250: String = "RESET") {
            last3250 = null
            lastTarget3250 = null
            lastFrameAt3250 = -1L
            consistentFrames3250 = 0
            state3250 = reason3250
        }

        fun track3250(
            candidates3250: List<Circle3250>,
            target3250: Circle3250,
            width3250: Int,
            height3250: Int,
            frameAt3250: Long
        ): Circle3250? {
            val previousTarget3250 = lastTarget3250
            if (lastFrameAt3250 >= 0L &&
                (frameAt3250 <= lastFrameAt3250 ||
                    frameAt3250 - lastFrameAt3250 > TRACK_MAX_GAP_MS3250 ||
                    frameW3250 != width3250 || frameH3250 != height3250 ||
                    (previousTarget3250 != null &&
                        (distance3250(previousTarget3250, target3250) >
                            .15f * target3250.radius3250 ||
                            abs(previousTarget3250.radius3250 - target3250.radius3250) >
                            .08f * target3250.radius3250)))
            ) {
                reset3250("TRACK_GEOMETRY_OR_TIME_RESET")
            }

            frameW3250 = width3250
            frameH3250 = height3250
            lastFrameAt3250 = frameAt3250
            lastTarget3250 = target3250

            val valid3250 = candidatesInSearch3250(
                candidates3250, target3250, width3250, height3250
            )
            if (valid3250.isEmpty()) {
                reset3250("NO_CIRCLE_IN_SEARCH")
                return null
            }

            val previous3250 = last3250
            val continued3250 = previous3250?.let { prev3250 ->
                valid3250.filter { c3250 ->
                    distance3250(c3250, prev3250) <=
                        MAX_STEP_CENTER_RADII3250 * prev3250.radius3250 &&
                        abs(c3250.radius3250 - prev3250.radius3250) <=
                        MAX_STEP_RADIUS_REL3250 * prev3250.radius3250
                }.minByOrNull { c3250 ->
                    distance3250(c3250, prev3250) / prev3250.radius3250 +
                        abs(ln(c3250.radius3250 / prev3250.radius3250))
                }
            }

            if (continued3250 != null) {
                last3250 = continued3250
                consistentFrames3250++
                state3250 = if (consistentFrames3250 >= REQUIRED_TRACK_FRAMES3250)
                    "TRACKED" else "ACQUIRING"
                return if (consistentFrames3250 >= REQUIRED_TRACK_FRAMES3250)
                    continued3250 else null
            }

            // Primer candidato o cambio brusco: empieza una adquisición nueva, sin dibujar.
            last3250 = select3250(valid3250, target3250, width3250, height3250)
            consistentFrames3250 = 1
            state3250 = if (previous3250 == null) "ACQUIRING" else "JUMP_REJECTED_REACQUIRE"
            return null
        }
    }
}
