package com.dg.precaldnp.ui

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln

/**
 * Guía A4 en vivo: sólo candidatos Hough reales. Nunca interpola ni fabrica un círculo.
 * No participa en la calibración del JPEG, la escala de Precal ni los FIL.
 */
internal object LiveGuideCircleChoice3250 {
    // La guia nominal se calcula para 350 mm, pero el circulo real puede
    // ocupar otro radio durante la aproximacion o el disparo manual.
    // La captura valida del 09-11-2026 estimo Z≈269 mm (ratio ≈350/269=1.30);
    // la ventana antigua 0.68..1.08 descartaba ese circulo fisico.
    // Evitamos tambien aceptar los arcos espurios de radio ~0.69 del nominal.
    // Estos limites SOLO afectan a Hough en vivo, nunca a la escala del JPEG.
    const val MIN_RADIUS_RATIO3250 = .85f
    const val MAX_RADIUS_RATIO3250 = 1.45f
    private const val MAX_CENTER_RADII3250 = .85f

    // Un círculo nuevo debe mantenerse coherente en fotogramas sucesivos.
    private const val MAX_STEP_CENTER_RADII3250 = .15f
    // Hough's instantaneous radius fluctuates by ~10% on the real 640x480 log.
    // Keep rejecting true wrong-circle jumps, but don't reacquire on ordinary noise.
    private const val MAX_STEP_RADIUS_REL3250 = .15f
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
        // Median of actual Hough observations: stabilizes 2-5 px radius jitter,
        // never fabricates a detection when this frame has no valid circle.
        private val recent3250 = ArrayList<Circle3250>(5)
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
            recent3250.clear()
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
                recent3250.add(continued3250)
                if (recent3250.size > 5) recent3250.removeAt(0)
                consistentFrames3250++
                state3250 = if (consistentFrames3250 >= REQUIRED_TRACK_FRAMES3250)
                    "TRACKED" else "ACQUIRING"
                if (consistentFrames3250 < REQUIRED_TRACK_FRAMES3250) return null
                fun median3250(values3250: List<Float>): Float {
                    val a3250 = values3250.sorted()
                    val mid3250 = a3250.size / 2
                    return if (a3250.size % 2 == 1) a3250[mid3250]
                    else (a3250[mid3250 - 1] + a3250[mid3250]) * .5f
                }
                // Output stays evidence-bound: all samples are accepted real
                // Hough observations from this continuous track.
                return Circle3250(
                    median3250(recent3250.map { it.x3250 }),
                    median3250(recent3250.map { it.y3250 }),
                    median3250(recent3250.map { it.radius3250 })
                )
            }

            // Primer candidato o cambio brusco: empieza una adquisición nueva, sin dibujar.
            last3250 = select3250(valid3250, target3250, width3250, height3250)
            recent3250.clear()
            last3250?.let(recent3250::add)
            consistentFrames3250 = 1
            state3250 = if (previous3250 == null) "ACQUIRING" else "JUMP_REJECTED_REACQUIRE"
            return null
        }
    }
}
