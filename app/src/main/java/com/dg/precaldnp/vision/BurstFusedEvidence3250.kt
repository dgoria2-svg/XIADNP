package com.dg.precaldnp.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.util.Log
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Auditoría experimental multi-captura.
 *
 * Registra cada frame sólo por las dos pupilas reales:
 * U = OD -> OI, V = perpendicular hacia abajo, escala = distancia pupilar.
 *
 * Registra todos los candidatos por las pupilas reales.
 *
 * Un candidato ANCLA conserva su geometría completa.
 * Los demás candidatos NO se fusionan por MAX: sólo pueden completar
 * tramos EDGE ausentes del ancla cuando existe consenso entre donantes
 * y ese consenso está conectado a una línea ya presente en el ancla.
 *
 * H/V final parte exclusivamente del ancla y sólo incorpora H/V del
 * donante en píxeles EDGE realmente agregados durante el completado.
 *
 * No usa FIL, HBOX/VBOX, bridgeY, máscaras ni contours.
 * Es evidencia, no decisión de aro.
 */
object BurstFusedEvidence3250 {

    private const val TAG = "BurstFusedEvidence3250"

    private data class Basis3250(
        val center3250: PointF,
        val ux3250: Float,
        val uy3250: Float,
        val vx3250: Float,
        val vy3250: Float,
        val pupilDistancePx3250: Float
    )

    private data class EyeEvidence3250(
        val roiGlobal3250: Rect,
        val w3250: Int,
        val h3250: Int,
        val hU83250: ByteArray,
        val vU83250: ByteArray,
        val edgeU83250: ByteArray
    )

    private data class FrameEvidence3250(
        val runTag3250: String,
        val phase3250: String,
        val basis3250: Basis3250,
        val od3250: EyeEvidence3250,
        val oi3250: EyeEvidence3250
    )

    private val sessions3250 =
        LinkedHashMap<String, LinkedHashMap<String, FrameEvidence3250>>()

    @Synchronized
    fun collectFrameFromBitmap3250(
        stillBmp3250: Bitmap,
        sessionId3250: String,
        runTag3250: String,
        phase3250: String,
        pupilOdGlobal3250: PointF,
        pupilOiGlobal3250: PointF,
        roiOdGlobal3250: Rect,
        roiOiGlobal3250: Rect
    ) {
        val basis3250 =
            buildBasis3250(
                pupilOdGlobal3250,
                pupilOiGlobal3250
            ) ?: run {
                Log.w(TAG, "BURST_FUSION_COLLECT3250 skip=$runTag3250 reason=invalid_pupils")
                return
            }

        val od3250 =
            buildEyeEvidence3250(
                stillBmp3250,
                roiOdGlobal3250
            ) ?: run {
                Log.w(TAG, "BURST_FUSION_COLLECT3250 skip=$runTag3250 reason=invalid_od_roi")
                return
            }

        val oi3250 =
            buildEyeEvidence3250(
                stillBmp3250,
                roiOiGlobal3250
            ) ?: run {
                Log.w(TAG, "BURST_FUSION_COLLECT3250 skip=$runTag3250 reason=invalid_oi_roi")
                return
            }

        val session3250 =
            sessions3250.getOrPut(sessionId3250) {
                LinkedHashMap()
            }

        session3250[runTag3250] =
            FrameEvidence3250(
                runTag3250 = runTag3250,
                phase3250 = phase3250,
                basis3250 = basis3250,
                od3250 = od3250,
                oi3250 = oi3250
            )

        Log.d(
            TAG,
            "BURST_FUSION_COLLECT3250 " +
                    "session=$sessionId3250 " +
                    "run=$runTag3250 " +
                    "phase=$phase3250 " +
                    "frames=${session3250.size} " +
                    "pupilDist=${String.format(Locale.US, "%.2f", basis3250.pupilDistancePx3250)}"
        )
    }

    @Synchronized
    fun finalizeAndSave3250(
        ctx3250: Context,
        sessionId3250: String,
        anchorRunTag3250: String? = null
    ): String? {
        val frames3250 =
            sessions3250.remove(sessionId3250)
                ?.values
                ?.toList()
                .orEmpty()

        if (frames3250.isEmpty()) {
            Log.w(TAG, "BURST_FUSION3250 session=$sessionId3250 frames=0 saved=false")
            return null
        }

        var minU3250 = Float.POSITIVE_INFINITY
        var maxU3250 = Float.NEGATIVE_INFINITY
        var minV3250 = Float.POSITIVE_INFINITY
        var maxV3250 = Float.NEGATIVE_INFINITY

        fun includeRoi3250(
            frame3250: FrameEvidence3250,
            roi3250: Rect
        ) {
            val xs3250 =
                floatArrayOf(
                    roi3250.left.toFloat(),
                    max(roi3250.left, roi3250.right - 1).toFloat()
                )

            val ys3250 =
                floatArrayOf(
                    roi3250.top.toFloat(),
                    max(roi3250.top, roi3250.bottom - 1).toFloat()
                )

            for (gy3250 in ys3250) {
                for (gx3250 in xs3250) {
                    val uv3250 =
                        toNormalizedUv3250(
                            frame3250.basis3250,
                            gx3250,
                            gy3250
                        )

                    minU3250 = min(minU3250, uv3250.first)
                    maxU3250 = max(maxU3250, uv3250.first)
                    minV3250 = min(minV3250, uv3250.second)
                    maxV3250 = max(maxV3250, uv3250.second)
                }
            }
        }

        frames3250.forEach { frame3250 ->
            includeRoi3250(frame3250, frame3250.od3250.roiGlobal3250)
            includeRoi3250(frame3250, frame3250.oi3250.roiGlobal3250)
        }

        if (
            !minU3250.isFinite() ||
            !maxU3250.isFinite() ||
            !minV3250.isFinite() ||
            !maxV3250.isFinite() ||
            maxU3250 <= minU3250 ||
            maxV3250 <= minV3250
        ) {
            Log.w(TAG, "BURST_FUSION3250 session=$sessionId3250 saved=false reason=invalid_bounds")
            return null
        }

        val pupilDistances3250 =
            frames3250
                .map { it.basis3250.pupilDistancePx3250 }
                .filter { it.isFinite() && it > 1f }
                .sorted()

        if (pupilDistances3250.isEmpty()) {
            return null
        }

        var canonicalPupilDistancePx3250 =
            pupilDistances3250[pupilDistances3250.size / 2]

        val marginPx3250 = 8
        val rangeU3250 = maxU3250 - minU3250
        val rangeV3250 = maxV3250 - minV3250

        canonicalPupilDistancePx3250 =
            min(
                canonicalPupilDistancePx3250,
                min(
                    (1600f - 2f * marginPx3250) / rangeU3250,
                    (1100f - 2f * marginPx3250) / rangeV3250
                )
            )

        if (
            !canonicalPupilDistancePx3250.isFinite() ||
            canonicalPupilDistancePx3250 <= 1f
        ) {
            return null
        }

        val outW3250 =
            (
                    ceil(rangeU3250 * canonicalPupilDistancePx3250).toInt() +
                            2 * marginPx3250
                    ).coerceAtLeast(64)

        val outH3250 =
            (
                    ceil(rangeV3250 * canonicalPupilDistancePx3250).toInt() +
                            2 * marginPx3250
                    ).coerceAtLeast(64)

        val n3250 = outW3250 * outH3250

        val registeredH3250 =
            ArrayList<ByteArray>(
                frames3250.size
            )

        val registeredV3250 =
            ArrayList<ByteArray>(
                frames3250.size
            )

        val registeredEdge3250 =
            ArrayList<ByteArray>(
                frames3250.size
            )

        // Registrar CADA candidato por las pupilas.
        // Todavía no se mezclan candidatos.
        frames3250.forEach { frame3250 ->

            val frameH3250 =
                ByteArray(n3250)

            val frameV3250 =
                ByteArray(n3250)

            val frameEdge3250 =
                ByteArray(n3250)

            for (y3250 in 0 until outH3250) {

                val vNorm3250 =
                    minV3250 +
                            (y3250 - marginPx3250) /
                            canonicalPupilDistancePx3250

                for (x3250 in 0 until outW3250) {

                    val uNorm3250 =
                        minU3250 +
                                (x3250 - marginPx3250) /
                                canonicalPupilDistancePx3250

                    val basis3250 =
                        frame3250.basis3250

                    val uPx3250 =
                        uNorm3250 *
                                basis3250.pupilDistancePx3250

                    val vPx3250 =
                        vNorm3250 *
                                basis3250.pupilDistancePx3250

                    val gx3250 =
                        basis3250.center3250.x +
                                uPx3250 * basis3250.ux3250 +
                                vPx3250 * basis3250.vx3250

                    val gy3250 =
                        basis3250.center3250.y +
                                uPx3250 * basis3250.uy3250 +
                                vPx3250 * basis3250.vy3250

                    val eye3250 =
                        when {

                            containsFloat3250(
                                frame3250.od3250.roiGlobal3250,
                                gx3250,
                                gy3250
                            ) ->
                                frame3250.od3250

                            containsFloat3250(
                                frame3250.oi3250.roiGlobal3250,
                                gx3250,
                                gy3250
                            ) ->
                                frame3250.oi3250

                            else ->
                                null
                        }

                    if (eye3250 == null) {
                        continue
                    }

                    val localX3250 =
                        gx3250 -
                                eye3250.roiGlobal3250.left

                    val localY3250 =
                        gy3250 -
                                eye3250.roiGlobal3250.top

                    val i3250 =
                        y3250 *
                                outW3250 +
                                x3250

                    frameH3250[i3250] =
                        sampleBilinearU83250(
                            eye3250.hU83250,
                            eye3250.w3250,
                            eye3250.h3250,
                            localX3250,
                            localY3250
                        )
                            .toByte()

                    frameV3250[i3250] =
                        sampleBilinearU83250(
                            eye3250.vU83250,
                            eye3250.w3250,
                            eye3250.h3250,
                            localX3250,
                            localY3250
                        )
                            .toByte()

                    // EDGE es binario y debe seguir fino:
                    // nearest neighbour, no bilinear.
                    frameEdge3250[i3250] =
                        sampleNearestU83250(
                            eye3250.edgeU83250,
                            eye3250.w3250,
                            eye3250.h3250,
                            localX3250,
                            localY3250
                        )
                            .toByte()
                }
            }

            registeredH3250 +=
                frameH3250

            registeredV3250 +=
                frameV3250

            registeredEdge3250 +=
                frameEdge3250
        }

        val anchorIndex3250 =
            anchorRunTag3250
                ?.let { requested3250 ->
                    frames3250
                        .indexOfFirst {
                            it.runTag3250 ==
                                    requested3250
                        }
                }
                ?.takeIf {
                    it >= 0
                }
                ?: 0

        val anchorFrame3250 =
            frames3250[
                anchorIndex3250
            ]

        val fusedH3250 =
            registeredH3250[
                anchorIndex3250
            ]
                .copyOf()

        val fusedV3250 =
            registeredV3250[
                anchorIndex3250
            ]
                .copyOf()

        val completedEdge3250 =
            registeredEdge3250[
                anchorIndex3250
            ]
                .copyOf()

        val donorCount3250 =
            frames3250.size -
                    1

        // Con 4 donantes, exigimos 2 coincidencias.
        // Con un único donante disponible, basta ese único candidato.
        val donorConsensusMin3250 =
            when {
                donorCount3250 <= 0 ->
                    Int.MAX_VALUE

                donorCount3250 == 1 ->
                    1

                else ->
                    2
            }

        val donorConsensus3250 =
            BooleanArray(n3250)

        val donorBestH3250 =
            ByteArray(n3250)

        val donorBestV3250 =
            ByteArray(n3250)

        var donorConsensusNz3250 =
            0

        if (
            donorCount3250 > 0
        ) {

            for (i3250 in 0 until n3250) {

                // Donde el ancla ya tiene EDGE, nadie la toca.
                if (
                    (completedEdge3250[i3250].toInt() and 0xFF) >=
                    128
                ) {
                    continue
                }

                var votes3250 =
                    0

                var bestStrength3250 =
                    -1

                var bestH3250 =
                    0

                var bestV3250 =
                    0

                for (
                    frameIndex3250 in
                    frames3250.indices
                ) {

                    if (
                        frameIndex3250 ==
                        anchorIndex3250
                    ) {
                        continue
                    }

                    val edgeValue3250 =
                        registeredEdge3250[
                            frameIndex3250
                        ][
                            i3250
                        ]
                            .toInt() and 0xFF

                    if (
                        edgeValue3250 <
                        128
                    ) {
                        continue
                    }

                    votes3250++

                    val hValue3250 =
                        registeredH3250[
                            frameIndex3250
                        ][
                            i3250
                        ]
                            .toInt() and 0xFF

                    val vValue3250 =
                        registeredV3250[
                            frameIndex3250
                        ][
                            i3250
                        ]
                            .toInt() and 0xFF

                    val strength3250 =
                        max(
                            hValue3250,
                            vValue3250
                        )

                    if (
                        strength3250 >
                        bestStrength3250
                    ) {
                        bestStrength3250 =
                            strength3250

                        bestH3250 =
                            hValue3250

                        bestV3250 =
                            vValue3250
                    }
                }

                if (
                    votes3250 >=
                    donorConsensusMin3250
                ) {

                    donorConsensus3250[i3250] =
                        true

                    donorBestH3250[i3250] =
                        bestH3250.toByte()

                    donorBestV3250[i3250] =
                        bestV3250.toByte()

                    donorConsensusNz3250++
                }
            }
        }

        // El ancla manda.
        //
        // El consenso de donantes sólo puede crecer desde una línea
        // que YA existe en el ancla. Así evitamos sumar componentes
        // aislados que aparecieron en otras capturas.
        val queue3250 =
            IntArray(n3250)

        var queueHead3250 =
            0

        var queueTail3250 =
            0

        for (i3250 in 0 until n3250) {

            if (
                (completedEdge3250[i3250].toInt() and 0xFF) >=
                128
            ) {

                queue3250[
                    queueTail3250++
                ] =
                    i3250
            }
        }

        var addedFromDonors3250 =
            0

        while (
            queueHead3250 <
            queueTail3250
        ) {

            val i3250 =
                queue3250[
                    queueHead3250++
                ]

            val x3250 =
                i3250 %
                        outW3250

            val y3250 =
                i3250 /
                        outW3250

            for (dy3250 in -1..1) {

                val yy3250 =
                    y3250 +
                            dy3250

                if (
                    yy3250 !in
                    0 until outH3250
                ) {
                    continue
                }

                for (dx3250 in -1..1) {

                    if (
                        dx3250 == 0 &&
                        dy3250 == 0
                    ) {
                        continue
                    }

                    val xx3250 =
                        x3250 +
                                dx3250

                    if (
                        xx3250 !in
                        0 until outW3250
                    ) {
                        continue
                    }

                    val j3250 =
                        yy3250 *
                                outW3250 +
                                xx3250

                    if (
                        !donorConsensus3250[
                            j3250
                        ]
                    ) {
                        continue
                    }

                    if (
                        (completedEdge3250[j3250].toInt() and 0xFF) >=
                        128
                    ) {
                        continue
                    }

                    completedEdge3250[j3250] =
                        255.toByte()

                    fusedH3250[j3250] =
                        donorBestH3250[j3250]

                    fusedV3250[j3250] =
                        donorBestV3250[j3250]

                    addedFromDonors3250++

                    queue3250[
                        queueTail3250++
                    ] =
                        j3250
                }
            }
        }

        var hNz3250 =
            0

        var vNz3250 =
            0

        var edgeNz3250 =
            0

        for (i3250 in 0 until n3250) {

            if (
                (fusedH3250[i3250].toInt() and 0xFF) >
                0
            ) {
                hNz3250++
            }

            if (
                (fusedV3250[i3250].toInt() and 0xFF) >
                0
            ) {
                vNz3250++
            }

            if (
                (completedEdge3250[i3250].toInt() and 0xFF) >=
                128
            ) {
                edgeNz3250++
            }
        }

        val pixels3250 =
            IntArray(n3250)

        for (i3250 in 0 until n3250) {

            val hValue3250 =
                fusedH3250[i3250]
                    .toInt() and 0xFF

            val vValue3250 =
                fusedV3250[i3250]
                    .toInt() and 0xFF

            // H rojo, V cyan.
            pixels3250[i3250] =
                Color.rgb(
                    hValue3250,
                    vValue3250,
                    vValue3250
                )
        }

        val edgePixels3250 =
            IntArray(n3250)

        for (i3250 in 0 until n3250) {

            val v3250 =
                completedEdge3250[i3250]
                    .toInt() and 0xFF

            edgePixels3250[i3250] =
                Color.rgb(
                    v3250,
                    v3250,
                    v3250
                )
        }

        val out3250 =
            Bitmap.createBitmap(
                outW3250,
                outH3250,
                Bitmap.Config.ARGB_8888
            )

        out3250.setPixels(
            pixels3250,
            0,
            outW3250,
            0,
            0,
            outW3250,
            outH3250
        )

        val edgeOut3250 =
            Bitmap.createBitmap(
                outW3250,
                outH3250,
                Bitmap.Config.ARGB_8888
            )

        edgeOut3250.setPixels(
            edgePixels3250,
            0,
            outW3250,
            0,
            0,
            outW3250,
            outH3250
        )

        try {
            val canvas3250 = Canvas(out3250)

            val axisPaint3250 =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(150, 255, 255, 255)
                    strokeWidth = 1.5f
                    style = Paint.Style.STROKE
                }

            val pupilPaint3250 =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    strokeWidth = 2f
                    style = Paint.Style.STROKE
                }

            fun xForU3250(u3250: Float): Float =
                marginPx3250 +
                        (u3250 - minU3250) *
                        canonicalPupilDistancePx3250

            fun yForV3250(v3250: Float): Float =
                marginPx3250 +
                        (v3250 - minV3250) *
                        canonicalPupilDistancePx3250

            val axisY3250 = yForV3250(0f)
            val axisX3250 = xForU3250(0f)

            canvas3250.drawLine(
                0f,
                axisY3250,
                outW3250.toFloat(),
                axisY3250,
                axisPaint3250
            )

            canvas3250.drawLine(
                axisX3250,
                0f,
                axisX3250,
                outH3250.toFloat(),
                axisPaint3250
            )

            canvas3250.drawCircle(
                xForU3250(-0.5f),
                axisY3250,
                7f,
                pupilPaint3250
            )

            canvas3250.drawCircle(
                xForU3250(0.5f),
                axisY3250,
                7f,
                pupilPaint3250
            )

            val uri3250 =
                EdgeMapPolylineDebugRenderer3250
                    .saveBitmapToGallery3250(
                        context = ctx3250,
                        bitmap = out3250,
                        name =
                            "BURST_ANCHOR_COMPLETED_EVIDENCE_" +
                                    sessionId3250 +
                                    "_3250.png"
                    )

            val edgeUri3250 =
                EdgeMapPolylineDebugRenderer3250
                    .saveBitmapToGallery3250(
                        context = ctx3250,
                        bitmap = edgeOut3250,
                        name =
                            "BURST_ANCHOR_COMPLETED_EDGE_" +
                                    sessionId3250 +
                                    "_3250.png"
                    )

            val onCount3250 =
                frames3250.count {
                    it.phase3250 == "TORCH_ON"
                }

            val offCount3250 =
                frames3250.count {
                    it.phase3250 == "TORCH_OFF"
                }

            Log.d(
                TAG,
                "BURST_FUSION3250 " +
                        "session=$sessionId3250 " +
                        "frames=${frames3250.size} " +
                        "on=$onCount3250 " +
                        "off=$offCount3250 " +
                        "size=${outW3250}x$outH3250 " +
                        "canonicalPupilDist=${String.format(Locale.US, "%.2f", canonicalPupilDistancePx3250)} " +
                        "anchor=${anchorFrame3250.runTag3250} " +
                        "anchorRequested=${anchorRunTag3250 ?: "null"} " +
                        "donorConsensusMin=$donorConsensusMin3250 " +
                        "donorConsensusNZ=$donorConsensusNz3250 " +
                        "addedFromDonors=$addedFromDonors3250 " +
                        "hFinalNZ=$hNz3250 " +
                        "vFinalNZ=$vNz3250 " +
                        "edgeNZ=$edgeNz3250 " +
                        "mode=REGISTER_REAL_PUPILS_ANCHOR_COMPLETE " +
                        "saved=${uri3250 != null} " +
                        "edgeSaved=${edgeUri3250 != null}"
            )

            return uri3250

        } finally {
            edgeOut3250.recycle()
            out3250.recycle()
        }
    }

    @Synchronized
    fun discardSession3250(
        sessionId3250: String
    ) {
        sessions3250.remove(sessionId3250)
    }

    private fun buildBasis3250(
        pupilOdGlobal3250: PointF,
        pupilOiGlobal3250: PointF
    ): Basis3250? {
        val dx3250 = pupilOiGlobal3250.x - pupilOdGlobal3250.x
        val dy3250 = pupilOiGlobal3250.y - pupilOdGlobal3250.y
        val length3250 = hypot(dx3250, dy3250)

        if (!length3250.isFinite() || length3250 <= 1f) return null

        val ux3250 = dx3250 / length3250
        val uy3250 = dy3250 / length3250

        var vx3250 = -uy3250
        var vy3250 = ux3250

        if (vy3250 < 0f) {
            vx3250 = -vx3250
            vy3250 = -vy3250
        }

        return Basis3250(
            center3250 =
                PointF(
                    (pupilOdGlobal3250.x + pupilOiGlobal3250.x) * 0.5f,
                    (pupilOdGlobal3250.y + pupilOiGlobal3250.y) * 0.5f
                ),
            ux3250 = ux3250,
            uy3250 = uy3250,
            vx3250 = vx3250,
            vy3250 = vy3250,
            pupilDistancePx3250 = length3250
        )
    }

    private fun toNormalizedUv3250(
        basis3250: Basis3250,
        gx3250: Float,
        gy3250: Float
    ): Pair<Float, Float> {
        val dx3250 = gx3250 - basis3250.center3250.x
        val dy3250 = gy3250 - basis3250.center3250.y

        val uPx3250 =
            dx3250 * basis3250.ux3250 +
                    dy3250 * basis3250.uy3250

        val vPx3250 =
            dx3250 * basis3250.vx3250 +
                    dy3250 * basis3250.vy3250

        return Pair(
            uPx3250 / basis3250.pupilDistancePx3250,
            vPx3250 / basis3250.pupilDistancePx3250
        )
    }

    private fun buildEyeEvidence3250(
        stillBmp3250: Bitmap,
        roi3250: Rect
    ): EyeEvidence3250? {
        if (
            roi3250.width() <= 1 ||
            roi3250.height() <= 1 ||
            roi3250.left < 0 ||
            roi3250.top < 0 ||
            roi3250.right > stillBmp3250.width ||
            roi3250.bottom > stillBmp3250.height
        ) {
            return null
        }

        val roiBmp3250 =
            Bitmap.createBitmap(
                stillBmp3250,
                roi3250.left,
                roi3250.top,
                roi3250.width(),
                roi3250.height()
            )

        val rgba3250 = Mat()
        val gray3250 = Mat()

        try {
            Utils.bitmapToMat(roiBmp3250, rgba3250)

            when (rgba3250.channels()) {
                4 ->
                    Imgproc.cvtColor(
                        rgba3250,
                        gray3250,
                        Imgproc.COLOR_RGBA2GRAY
                    )

                3 ->
                    Imgproc.cvtColor(
                        rgba3250,
                        gray3250,
                        Imgproc.COLOR_RGB2GRAY
                    )

                1 ->
                    rgba3250.copyTo(gray3250)

                else ->
                    return null
            }

            val grayU83250 =
                ByteArray(
                    roi3250.width() *
                            roi3250.height()
                )

            gray3250.get(0, 0, grayU83250)

            val evidence3250 =
                LegacyRimRepro3250
                    .buildEvidence3250(
                        grayU83250 = grayU83250,
                        w3250 = roi3250.width(),
                        h3250 = roi3250.height()
                    )

            return EyeEvidence3250(
                roiGlobal3250 = Rect(roi3250),
                w3250 = roi3250.width(),
                h3250 = roi3250.height(),
                hU83250 = evidence3250.hEvidenceU83250,
                vU83250 = evidence3250.vEvidenceU83250,
                edgeU83250 = evidence3250.edgeBinaryU83250
            )

        } finally {
            gray3250.release()
            rgba3250.release()
            roiBmp3250.recycle()
        }
    }

    private fun containsFloat3250(
        roi3250: Rect,
        x3250: Float,
        y3250: Float
    ): Boolean =
        x3250 >= roi3250.left.toFloat() &&
                x3250 <= (roi3250.right - 1).toFloat() &&
                y3250 >= roi3250.top.toFloat() &&
                y3250 <= (roi3250.bottom - 1).toFloat()

    private fun sampleNearestU83250(
        data3250: ByteArray,
        w3250: Int,
        h3250: Int,
        x3250: Float,
        y3250: Float
    ): Int {

        if (
            x3250 < 0f ||
            y3250 < 0f ||
            x3250 > (w3250 - 1).toFloat() ||
            y3250 > (h3250 - 1).toFloat()
        ) {
            return 0
        }

        val xx3250 =
            x3250
                .roundToInt()
                .coerceIn(
                    0,
                    w3250 - 1
                )

        val yy3250 =
            y3250
                .roundToInt()
                .coerceIn(
                    0,
                    h3250 - 1
                )

        return data3250[
            yy3250 *
                    w3250 +
                    xx3250
        ]
            .toInt() and 0xFF
    }

    private fun sampleBilinearU83250(
        data3250: ByteArray,
        w3250: Int,
        h3250: Int,
        x3250: Float,
        y3250: Float
    ): Int {
        if (
            x3250 < 0f ||
            y3250 < 0f ||
            x3250 > (w3250 - 1).toFloat() ||
            y3250 > (h3250 - 1).toFloat()
        ) {
            return 0
        }

        val x03250 =
            floor(x3250.toDouble())
                .toInt()
                .coerceIn(0, w3250 - 1)

        val y03250 =
            floor(y3250.toDouble())
                .toInt()
                .coerceIn(0, h3250 - 1)

        val x13250 = min(x03250 + 1, w3250 - 1)
        val y13250 = min(y03250 + 1, h3250 - 1)

        val fx3250 = x3250 - x03250
        val fy3250 = y3250 - y03250

        fun value3250(
            xLocal3250: Int,
            yLocal3250: Int
        ): Float =
            (data3250[yLocal3250 * w3250 + xLocal3250].toInt() and 0xFF)
                .toFloat()

        val a3250 = value3250(x03250, y03250)
        val b3250 = value3250(x13250, y03250)
        val c3250 = value3250(x03250, y13250)
        val d3250 = value3250(x13250, y13250)

        val top3250 =
            a3250 +
                    (b3250 - a3250) *
                    fx3250

        val bottom3250 =
            c3250 +
                    (d3250 - c3250) *
                    fx3250

        return (
                top3250 +
                        (bottom3250 - top3250) *
                        fy3250
                )
            .toInt()
            .coerceIn(0, 255)
    }
}
