package com.dg.precaldnp.vision

import android.graphics.PointF
import android.util.Log
import org.opencv.core.Rect
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot

/**
 * Poda geométrica previa a cualquier autoridad FIL.
 *
 * Hace solamente dos cosas:
 * 1) corta una polyline cerrada en quiebres locales bruscos de tangente;
 * 2) descarta residuos obvios demasiado cortos.
 *
 * El resto de los fragmentos vuelve a pasar por el filtro estructural existente.
 * No une fragmentos. No usa FIL, HBOX, VBOX, escala, pose ni pupila.
 */
object PolylineTangentCutDiscard3250 {

    private const val TAG = "PolylineTangentCut3250"

    // CHAIN_APPROX_NONE entrega puntos prácticamente pixel a pixel.
    // Se mide la tangente a ambos lados con una ventana corta para ignorar
    // el serrucho de 1 px sin suavizar una esquina real.
    private const val TANGENT_WINDOW_PTS_3250 = 6

    // Umbral deliberadamente conservador: sólo cortar giros muy bruscos.
    private const val ABRUPT_TURN_DEG_3250 = 65f

    private const val MIN_PARENT_POINTS_TO_SPLIT_3250 = 32

    // Después del corte no intentamos decidir todavía qué fragmento es aro.
    // Sólo descartamos residuos inequívocamente pequeños; los demás pasan
    // al filtro estructural que ya existe en DnpFacePipeline3250.
    private const val MIN_FRAGMENT_POINTS_3250 = 14
    private const val MIN_FRAGMENT_ARC_PX_3250 = 16f

    private data class SplitResult3250(
        val fragments3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val cutIndices3250: List<Int>,
        val cutAnglesDeg3250: List<Float>
    )

    fun cutAndDiscard3250(
        eyeLabel3250: String,
        input3250: List<EdgeMapPolylineDebug3250.Polyline3250>
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {
        if (input3250.isEmpty()) return emptyList()

        val out3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>(input3250.size)
        var splitParents3250 = 0
        var cuts3250 = 0
        var droppedFragments3250 = 0

        input3250.forEachIndexed { polyId3250, poly3250 ->
            val split3250 = splitAtAbruptTurns3250(poly3250)

            // Un único corte no divide un contorno cerrado: en ese caso no tocamos nada.
            if (split3250.cutIndices3250.size < 2) {
                out3250.add(poly3250)
                return@forEachIndexed
            }

            splitParents3250++
            cuts3250 += split3250.cutIndices3250.size

            Log.d(
                TAG,
                "TANGENT_SPLIT3250[$eyeLabel3250] " +
                        "polyId=$polyId3250 cuts=${split3250.cutIndices3250} " +
                        "angles=${split3250.cutAnglesDeg3250.map { String.format(Locale.US, \"%.1f\", it) }} " +
                        "fragments=${split3250.fragments3250.size} usesFil=false merges=false"
            )

            split3250.fragments3250.forEachIndexed { fragmentId3250, fragment3250 ->
                val keep3250 =
                    fragment3250.pointCount >= MIN_FRAGMENT_POINTS_3250 &&
                            fragment3250.perimeterPx >= MIN_FRAGMENT_ARC_PX_3250

                if (keep3250) {
                    out3250.add(fragment3250)
                } else {
                    droppedFragments3250++
                    Log.d(
                        TAG,
                        "TANGENT_FRAGMENT_DROP3250[$eyeLabel3250] " +
                                "polyId=$polyId3250 fragment=$fragmentId3250 " +
                                "pts=${fragment3250.pointCount} " +
                                "arc=${String.format(Locale.US, \"%.1f\", fragment3250.perimeterPx)} " +
                                "reason=short_after_abrupt_cut usesFil=false merges=false"
                    )
                }
            }
        }

        Log.d(
            TAG,
            "TANGENT_CUT_DISCARD3250[$eyeLabel3250] " +
                    "input=${input3250.size} output=${out3250.size} " +
                    "splitParents=$splitParents3250 cuts=$cuts3250 " +
                    "droppedFragments=$droppedFragments3250 " +
                    "windowPts=$TANGENT_WINDOW_PTS_3250 thresholdDeg=$ABRUPT_TURN_DEG_3250 " +
                    "usesFil=false usesPupil=false merges=false"
        )

        return out3250
    }

    private fun splitAtAbruptTurns3250(
        parent3250: EdgeMapPolylineDebug3250.Polyline3250
    ): SplitResult3250 {
        val pts3250 = parent3250.pointsLocal
        val n3250 = pts3250.size
        val k3250 = TANGENT_WINDOW_PTS_3250

        if (n3250 < MIN_PARENT_POINTS_TO_SPLIT_3250 || n3250 < k3250 * 2 + 4) {
            return SplitResult3250(listOf(parent3250), emptyList(), emptyList())
        }

        val angleByIndex3250 = FloatArray(n3250)
        val abrupt3250 = BooleanArray(n3250)

        for (i3250 in 0 until n3250) {
            val before3250 = pts3250[(i3250 - k3250 + n3250) % n3250]
            val center3250 = pts3250[i3250]
            val after3250 = pts3250[(i3250 + k3250) % n3250]

            val v1x3250 = center3250.x - before3250.x
            val v1y3250 = center3250.y - before3250.y
            val v2x3250 = after3250.x - center3250.x
            val v2y3250 = after3250.y - center3250.y

            val l13250 = hypot(v1x3250.toDouble(), v1y3250.toDouble()).toFloat()
            val l23250 = hypot(v2x3250.toDouble(), v2y3250.toDouble()).toFloat()
            if (l13250 < 2f || l23250 < 2f) continue

            val turn3250 =
                angleDiffDeg3250(
                    atan2(v1y3250, v1x3250),
                    atan2(v2y3250, v2x3250)
                )

            angleByIndex3250[i3250] = turn3250
            abrupt3250[i3250] = turn3250 >= ABRUPT_TURN_DEG_3250
        }

        // Un quiebre real produce varios índices vecinos por la ventana de tangente.
        // Se compactan en un solo corte tomando el máximo giro del grupo.
        val clusters3250 = ArrayList<MutableList<Int>>()
        var i3250 = 0
        while (i3250 < n3250) {
            if (!abrupt3250[i3250]) {
                i3250++
                continue
            }

            val cluster3250 = ArrayList<Int>()
            while (i3250 < n3250 && abrupt3250[i3250]) {
                cluster3250.add(i3250)
                i3250++
            }
            clusters3250.add(cluster3250)
        }

        // findContours devuelve un recorrido cerrado. Si el mismo cluster cruza
        // el índice cero, compactamos sus dos partes. Esto NO une polilíneas.
        if (
            clusters3250.size >= 2 &&
            clusters3250.first().firstOrNull() == 0 &&
            clusters3250.last().lastOrNull() == n3250 - 1
        ) {
            val wrapped3250 = ArrayList<Int>()
            wrapped3250.addAll(clusters3250.last())
            wrapped3250.addAll(clusters3250.first())
            clusters3250.removeAt(clusters3250.lastIndex)
            clusters3250.removeAt(0)
            clusters3250.add(0, wrapped3250)
        }

        val cuts3250 =
            clusters3250
                .mapNotNull { cluster3250 ->
                    cluster3250.maxByOrNull { idx3250 -> angleByIndex3250[idx3250] }
                }
                .distinct()
                .sorted()

        if (cuts3250.size < 2) {
            return SplitResult3250(listOf(parent3250), emptyList(), emptyList())
        }

        val fragments3250 =
            ArrayList<EdgeMapPolylineDebug3250.Polyline3250>(cuts3250.size)

        for (c3250 in cuts3250.indices) {
            val start3250 = cuts3250[c3250]
            val end3250 = cuts3250[(c3250 + 1) % cuts3250.size]
            val fragPts3250 = ArrayList<PointF>()

            var idx3250 = start3250
            fragPts3250.add(PointF(pts3250[idx3250].x, pts3250[idx3250].y))

            var guard3250 = 0
            while (idx3250 != end3250 && guard3250 <= n3250) {
                idx3250 = (idx3250 + 1) % n3250
                fragPts3250.add(PointF(pts3250[idx3250].x, pts3250[idx3250].y))
                guard3250++
            }

            if (fragPts3250.size >= 2) {
                fragments3250.add(buildFragment3250(parent3250, fragPts3250))
            }
        }

        return SplitResult3250(
            fragments3250 = fragments3250.ifEmpty { listOf(parent3250) },
            cutIndices3250 = cuts3250,
            cutAnglesDeg3250 = cuts3250.map { angleByIndex3250[it] }
        )
    }

    private fun buildFragment3250(
        parent3250: EdgeMapPolylineDebug3250.Polyline3250,
        ptsLocal3250: List<PointF>
    ): EdgeMapPolylineDebug3250.Polyline3250 {
        val offsetX3250 =
            if (parent3250.pointsLocal.isNotEmpty() && parent3250.pointsGlobal.isNotEmpty()) {
                parent3250.pointsGlobal.first().x - parent3250.pointsLocal.first().x
            } else {
                0f
            }

        val offsetY3250 =
            if (parent3250.pointsLocal.isNotEmpty() && parent3250.pointsGlobal.isNotEmpty()) {
                parent3250.pointsGlobal.first().y - parent3250.pointsLocal.first().y
            } else {
                0f
            }

        val local3250 = ptsLocal3250.map { PointF(it.x, it.y) }
        val global3250 = local3250.map { PointF(it.x + offsetX3250, it.y + offsetY3250) }

        var minX3250 = Float.POSITIVE_INFINITY
        var minY3250 = Float.POSITIVE_INFINITY
        var maxX3250 = Float.NEGATIVE_INFINITY
        var maxY3250 = Float.NEGATIVE_INFINITY
        var arc3250 = 0.0

        local3250.forEachIndexed { index3250, p3250 ->
            if (p3250.x < minX3250) minX3250 = p3250.x
            if (p3250.y < minY3250) minY3250 = p3250.y
            if (p3250.x > maxX3250) maxX3250 = p3250.x
            if (p3250.y > maxY3250) maxY3250 = p3250.y

            if (index3250 > 0) {
                val q3250 = local3250[index3250 - 1]
                arc3250 +=
                    hypot(
                        (p3250.x - q3250.x).toDouble(),
                        (p3250.y - q3250.y).toDouble()
                    )
            }
        }

        val x3250 = floor(minX3250.toDouble()).toInt()
        val y3250 = floor(minY3250.toDouble()).toInt()
        val w3250 =
            (ceil(maxX3250.toDouble()) - floor(minX3250.toDouble()) + 1.0)
                .toInt()
                .coerceAtLeast(1)
        val h3250 =
            (ceil(maxY3250.toDouble()) - floor(minY3250.toDouble()) + 1.0)
                .toInt()
                .coerceAtLeast(1)

        return EdgeMapPolylineDebug3250.Polyline3250(
            pointsLocal = local3250,
            pointsGlobal = global3250,
            areaPx = 0.0,
            perimeterPx = arc3250,
            bboxLocal = Rect(x3250, y3250, w3250, h3250),
            pointCount = local3250.size
        )
    }

    private fun angleDiffDeg3250(
        a3250: Float,
        b3250: Float
    ): Float {
        var d3250 = ((b3250 - a3250) * 180f / PI.toFloat()) % 360f
        if (d3250 < -180f) d3250 += 360f
        if (d3250 > 180f) d3250 -= 360f
        return abs(d3250)
    }
}
