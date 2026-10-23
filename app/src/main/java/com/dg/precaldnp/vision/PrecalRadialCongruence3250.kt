package com.dg.precaldnp.vision

import kotlin.math.abs
import kotlin.math.max

/**
 * Auditoria pasiva de congruencia radial FACE.
 *
 * Nunca construye evidencia ni mueve una pose. Opera sobre el PRIMER impacto
 * real de cada rayo y conserva el original. NaN significa SIN_EVIDENCIA.
 *
 * Una isla de impactos continua pero separada por un salto grande de una
 * secuencia mejor sustentada no puede prolongar el contorno aceptado.
 */
object PrecalRadialCongruence3250 {
    enum class State3250 { CONGRUENT, RADIAL_JUMP, NO_EVIDENCE, SHORT_RUN }

    data class Result3250(
        val original3250: FloatArray,
        val accepted3250: FloatArray,
        val states3250: Array<State3250>,
        val validCount3250: Int,
        val rejectedCount3250: Int,
        val coverage3250: Float,
        val retainedRuns3250: Int
    )

    /**
     * Compara rayos vecinos; el umbral está en px y se deriva de una distancia
     * física en el consumidor. No usa r(FIL) para aceptar impactos.
     */
    fun classify3250(
        firstRadii3250: FloatArray,
        jumpTolerancePx3250: Float,
        minRun3250: Int = 3
    ): Result3250 {
        require(jumpTolerancePx3250.isFinite() && jumpTolerancePx3250 > 0f)
        require(minRun3250 >= 1)
        val n3250 = firstRadii3250.size
        val input3250 = firstRadii3250.copyOf()
        val kept3250 = FloatArray(n3250) { Float.NaN }
        val states3250 = Array(n3250) { State3250.NO_EVIDENCE }
        if (n3250 == 0) {
            return Result3250(input3250, kept3250, states3250, 0, 0, 0f, 0)
        }

        fun valid3250(i3250: Int) =
            input3250[i3250].isFinite() && input3250[i3250] > 0f

        // Cortar el anillo en una discontinuidad para resolver bien 799 -> 0.
        val seam3250 = (0 until n3250).firstOrNull { i3250 ->
            val next3250 = (i3250 + 1) % n3250
            !valid3250(i3250) || !valid3250(next3250) ||
                abs(input3250[i3250] - input3250[next3250]) > jumpTolerancePx3250
        }
        val start3250 = if (seam3250 == null) 0 else (seam3250 + 1) % n3250
        val runs3250 = ArrayList<List<Int>>()
        var current3250 = ArrayList<Int>()
        fun flush3250() {
            if (current3250.isNotEmpty()) runs3250.add(current3250)
            current3250 = ArrayList()
        }

        for (step3250 in 0 until n3250) {
            val i3250 = (start3250 + step3250) % n3250
            if (!valid3250(i3250)) {
                flush3250()
                continue
            }
            val prev3250 = current3250.lastOrNull()
            if (prev3250 != null &&
                abs(input3250[i3250] - input3250[prev3250]) > jumpTolerancePx3250
            ) flush3250()
            current3250.add(i3250)
        }
        flush3250()

        // Una isla breve (50,50) no prevalece frente a un contorno
        // con más soporte angular (20,20,21). En caso de empate, la auditoría
        // no elige por radio: conserva todos los tramos empatados.
        val supported3250 = runs3250.filter { it.size >= minRun3250 }
        val longest3250 = supported3250.maxOfOrNull { it.size } ?: 0
        val winning3250 = supported3250.filter { it.size == longest3250 }
        val acceptedIndices3250 = winning3250.flatMap { it }.toSet()
        var acceptedCount3250 = 0
        var rejectedCount3250 = 0
        for (i3250 in 0 until n3250) {
            if (!valid3250(i3250)) continue
            if (i3250 in acceptedIndices3250) {
                kept3250[i3250] = input3250[i3250]
                states3250[i3250] = State3250.CONGRUENT
                acceptedCount3250++
            } else {
                val run3250 = runs3250.firstOrNull { i3250 in it }
                states3250[i3250] =
                    if (run3250 != null && run3250.size < minRun3250)
                        State3250.SHORT_RUN else State3250.RADIAL_JUMP
                rejectedCount3250++
            }
        }
        return Result3250(
            input3250, kept3250, states3250,
            acceptedCount3250, rejectedCount3250,
            acceptedCount3250.toFloat() / max(1, n3250), winning3250.size
        )
    }
}
