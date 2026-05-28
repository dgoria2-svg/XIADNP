package com.dg.precaldnp.vision

import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

object FilParser3250 {

    data class FilRadii3250(
        val radiiMm: DoubleArray,
        val n: Int,
        val hboxMm: Double?,
        val vboxMm: Double?,
        val eyesizMm: Double?,
        val fedMm: Double?,
        val circMm: Double?,
        val angleHundredths: IntArray?,
        val traceFmt3250: String? = null
    )

    fun parseFromText(text: String, expectedN: Int = 800): FilRadii3250 {
        val values = ArrayList<Double>(expectedN)
        val angles = ArrayList<Int>(expectedN)

        fun parseMmField(fieldName: String): Double? {
            val re = Regex("""(?i)\b${fieldName}\s*=\s*([-+]?\d+(?:\.\d+)?)""")
            val m = re.find(text) ?: return null
            val raw = m.groupValues[1].toDoubleOrNull() ?: return null
            return if (raw >= 200.0) raw / 100.0 else raw
        }

        val hboxMm = parseMmField("HBOX")
        val vboxMm = parseMmField("VBOX")
        val eyesizMm = parseMmField("EYESIZ")
        val fedMm = parseMmField("FED")
        val circMm = parseMmField("CIRC")
        val traceFmt3250 = Regex("""(?im)^\s*TRCFMT\s*=\s*([^\r\n]+)""")
            .find(text)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()

        val dataLine = Regex("""(?m)^\s*([RA])\s*=\s*(.+)$""")
        for (m in dataLine.findAll(text)) {
            val kind = m.groupValues[1].uppercase()
            val tokens = m.groupValues[2]
                .replace(',', ';')
                .split(';', ' ', '\t')
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            when (kind) {
                "R" -> {
                    for (t in tokens) {
                        val v = t.toDoubleOrNull() ?: continue
                        values += if (v >= 200.0) v / 100.0 else v
                        if (values.size >= expectedN) break
                    }
                }

                "A" -> {
                    for (t in tokens) {
                        val v = t.toDoubleOrNull() ?: continue
                        angles += angleTokenToHundredths3250(v)
                        if (angles.size >= expectedN) break
                    }
                }
            }
        }

        val out = DoubleArray(expectedN)
        val nReal = min(values.size, expectedN)
        for (i in 0 until nReal) out[i] = values[i]
        for (i in nReal until expectedN) out[i] = if (nReal > 0) out[nReal - 1] else 0.0

        val angleOut = if (angles.size >= nReal && nReal > 0) {
            IntArray(expectedN) { i ->
                when {
                    i < angles.size -> angles[i]
                    else -> angles.last()
                }
            }
        } else {
            null
        }

        return FilRadii3250(
            radiiMm = out,
            n = nReal,
            hboxMm = hboxMm,
            vboxMm = vboxMm,
            eyesizMm = eyesizMm,
            fedMm = fedMm,
            circMm = circMm,
            angleHundredths = angleOut,
            traceFmt3250 = traceFmt3250
        )
    }

    fun parseFromFile(file: File, expectedN: Int = 800): FilRadii3250 =
        parseFromText(file.readText(), expectedN)

    private fun angleTokenToHundredths3250(raw: Double): Int {
        val hundredths = if (raw > 360.0) raw.roundToInt() else (raw * 100.0).roundToInt()
        val normalized = ((hundredths % 36_000) + 36_000) % 36_000
        return normalized
    }
}
